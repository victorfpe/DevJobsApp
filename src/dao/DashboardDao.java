package dao;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Consultas SQL do dashboard da empresa.
 * Cada gráfico e cada cartão é alimentado por uma consulta.
 */
public class DashboardDao {

    /** Filtros escolhidos na tela. 0 ou "" significa "todos". */
    public static class Filtro {
        public int ano;
        public int mes;
        public int idVaga;
        public String statusCandidato = "";
    }

    // Data em que a vaga terminou: hoje se ainda está aberta
    private static final String FIM_VAGA = "CASE WHEN v.status = 'ABERTA' OR v.data_encerramento IS NULL "
            + "THEN CURRENT_DATE ELSE v.data_encerramento END";
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String DIAS_VAGA = "TIMESTAMPDIFF(DAY, v.data_abertura, " + FIM_VAGA + ")";

    // ------------------------------------------------------------ conexão

    private Connection abrirConexao() throws SQLException {
        ConexaoBanco conexaoBanco = new ConexaoBanco();
        if (!conexaoBanco.conectar()) {
            throw new SQLException("não foi possível conectar ao banco");
        }
        return conexaoBanco.getConnection();
    }

    // ------------------------------------------------------------ pedaços de WHERE dos filtros

    // empresa + vaga escolhida
    private String filtroVaga() {
        return " v.id_empresa = ? AND (? = 0 OR v.id = ?) ";
    }

    private List<Object> parametrosVaga(int idEmpresa, Filtro filtro) {
        return new ArrayList<>(Arrays.asList(idEmpresa, filtro.idVaga, filtro.idVaga));
    }

    // período (mês e ano) aplicado a uma coluna de data
    private String filtroPeriodo(String coluna) {
        return " AND (? = 0 OR YEAR(" + coluna + ") = ?) AND (? = 0 OR MONTH(" + coluna + ") = ?) ";
    }

    private void adicionarPeriodo(List<Object> parametros, Filtro filtro) {
        parametros.addAll(Arrays.asList(filtro.ano, filtro.ano, filtro.mes, filtro.mes));
    }

    // status do candidato
    private String filtroStatus() {
        return " AND (? = '' OR ca.status = ?) ";
    }

    private void adicionarStatus(List<Object> parametros, Filtro filtro) {
        parametros.addAll(Arrays.asList(filtro.statusCandidato, filtro.statusCandidato));
    }

    // ------------------------------------------------------------ execução

    private PreparedStatement preparar(Connection conexao, String sql, List<Object> parametros) throws SQLException {
        PreparedStatement comando = conexao.prepareStatement(sql);
        for (int i = 0; i < parametros.size(); i++) {
            comando.setObject(i + 1, parametros.get(i));
        }
        return comando;
    }

    // consulta de duas colunas (texto, número) -> mapa
    private Map<String, Integer> consultarMapa(String sql, List<Object> parametros) throws SQLException {
        Map<String, Integer> mapa = new LinkedHashMap<>();
        try (Connection conexao = abrirConexao();
             PreparedStatement comando = preparar(conexao, sql, parametros);
             ResultSet resultado = comando.executeQuery()) {
            while (resultado.next()) {
                mapa.put(resultado.getString(1), resultado.getInt(2));
            }
        }
        return mapa;
    }

    // ------------------------------------------------------------ opções dos filtros

    public String nomeEmpresa(int idEmpresa) throws SQLException {
        try (Connection conexao = abrirConexao();
             PreparedStatement comando = preparar(conexao, "SELECT nome FROM empresa WHERE id = ?", List.of(idEmpresa));
             ResultSet resultado = comando.executeQuery()) {
            return resultado.next() ? resultado.getString(1) : "Empresa " + idEmpresa;
        }
    }

    public List<Integer> listarAnos(int idEmpresa) throws SQLException {
        List<Integer> anos = new ArrayList<>();
        String sql = "SELECT DISTINCT YEAR(data_abertura) AS ano FROM vaga WHERE id_empresa = ? ORDER BY ano DESC";
        try (Connection conexao = abrirConexao();
             PreparedStatement comando = preparar(conexao, sql, List.of(idEmpresa));
             ResultSet resultado = comando.executeQuery()) {
            while (resultado.next()) {
                anos.add(resultado.getInt(1));
            }
        }
        return anos;
    }

    // cada item: {id, título}
    public List<String[]> listarVagas(int idEmpresa) throws SQLException {
        List<String[]> vagas = new ArrayList<>();
        String sql = "SELECT id, titulo FROM vaga WHERE id_empresa = ? ORDER BY titulo";
        try (Connection conexao = abrirConexao();
             PreparedStatement comando = preparar(conexao, sql, List.of(idEmpresa));
             ResultSet resultado = comando.executeQuery()) {
            while (resultado.next()) {
                vagas.add(new String[]{resultado.getString(1), resultado.getString(2)});
            }
        }
        return vagas;
    }

    // ------------------------------------------------------------ 1. VAGAS

    /** Devolve {total, abertas, encerradas, média de dias disponível}. */
    public double[] resumoVagas(int idEmpresa, Filtro filtro) throws SQLException {
        String sql = "SELECT COUNT(*), "
                + "SUM(CASE WHEN v.status = 'ABERTA' THEN 1 ELSE 0 END), "
                + "SUM(CASE WHEN v.status = 'ENCERRADA' THEN 1 ELSE 0 END), "
                + "AVG(" + DIAS_VAGA + ") "
                + "FROM vaga v WHERE" + filtroVaga() + filtroPeriodo("v.data_abertura");
        List<Object> parametros = parametrosVaga(idEmpresa, filtro);
        adicionarPeriodo(parametros, filtro);

        try (Connection conexao = abrirConexao();
             PreparedStatement comando = preparar(conexao, sql, parametros);
             ResultSet resultado = comando.executeQuery()) {
            resultado.next();
            return new double[]{resultado.getInt(1), resultado.getInt(2), resultado.getInt(3), resultado.getDouble(4)};
        }
    }

    /** Vagas por ano de abertura (não usa o filtro de período, para mostrar a evolução). */
    public Map<String, Integer> vagasPorAno(int idEmpresa, Filtro filtro) throws SQLException {
        String sql = "SELECT YEAR(v.data_abertura) AS ano, COUNT(*) FROM vaga v WHERE" + filtroVaga()
                + "GROUP BY YEAR(v.data_abertura) ORDER BY ano";
        return consultarMapa(sql, parametrosVaga(idEmpresa, filtro));
    }

    /** Linhas: título, área, status, abertura, encerramento, dias disponível, inscritos. */
    public List<Object[]> tempoDasVagas(int idEmpresa, Filtro filtro) throws SQLException {
        String sql = "SELECT v.titulo, v.area, v.status, v.data_abertura, v.data_encerramento, "
                + DIAS_VAGA + " AS dias, "
                + "(SELECT COUNT(*) FROM candidatura ca WHERE ca.id_vaga = v.id) AS inscritos "
                + "FROM vaga v WHERE" + filtroVaga() + filtroPeriodo("v.data_abertura")
                + "ORDER BY dias DESC";
        List<Object> parametros = parametrosVaga(idEmpresa, filtro);
        adicionarPeriodo(parametros, filtro);

        List<Object[]> linhas = new ArrayList<>();
        try (Connection conexao = abrirConexao();
             PreparedStatement comando = preparar(conexao, sql, parametros);
             ResultSet resultado = comando.executeQuery()) {
            while (resultado.next()) {
                Date abertura = resultado.getDate(4);
                Date encerramento = resultado.getDate(5);
                boolean aberta = "ABERTA".equals(resultado.getString(3));
                linhas.add(new Object[]{
                    resultado.getString(1),
                    resultado.getString(2),
                    aberta ? "Aberta" : "Encerrada",
                    abertura == null ? "-" : abertura.toLocalDate().format(DATA_BR),
                    aberta || encerramento == null ? "-" : encerramento.toLocalDate().format(DATA_BR),
                    resultado.getInt(6),
                    resultado.getInt(7)
                });
            }
        }
        return linhas;
    }

    // ------------------------------------------------------------ 2. CANDIDATOS

    public int totalCandidatos(int idEmpresa, Filtro filtro) throws SQLException {
        String sql = "SELECT COUNT(DISTINCT ca.id_candidato) FROM candidatura ca "
                + "JOIN vaga v ON v.id = ca.id_vaga WHERE" + filtroVaga() + filtroStatus()
                + filtroPeriodo("ca.data_inscricao");
        List<Object> parametros = parametrosVaga(idEmpresa, filtro);
        adicionarStatus(parametros, filtro);
        adicionarPeriodo(parametros, filtro);
        try (Connection conexao = abrirConexao();
             PreparedStatement comando = preparar(conexao, sql, parametros);
             ResultSet resultado = comando.executeQuery()) {
            resultado.next();
            return resultado.getInt(1);
        }
    }

    /** Candidaturas por mês de um ano (não usa o filtro de mês). */
    public Map<String, Integer> candidaturasPorMes(int idEmpresa, Filtro filtro, int ano) throws SQLException {
        String sql = "SELECT MONTH(ca.data_inscricao), COUNT(*) FROM candidatura ca "
                + "JOIN vaga v ON v.id = ca.id_vaga WHERE" + filtroVaga() + filtroStatus()
                + "AND YEAR(ca.data_inscricao) = ? GROUP BY MONTH(ca.data_inscricao)";
        List<Object> parametros = parametrosVaga(idEmpresa, filtro);
        adicionarStatus(parametros, filtro);
        parametros.add(ano);
        return consultarMapa(sql, parametros);
    }

    /** As 10 vagas com mais candidaturas (vagas sem inscritos aparecem com 0). */
    public Map<String, Integer> candidaturasPorVaga(int idEmpresa, Filtro filtro) throws SQLException {
        String sql = "SELECT v.titulo, COUNT(ca.id) AS qtd FROM vaga v "
                + "LEFT JOIN candidatura ca ON ca.id_vaga = v.id" + filtroStatus()
                + filtroPeriodo("ca.data_inscricao")
                + "WHERE" + filtroVaga()
                + "GROUP BY v.id, v.titulo ORDER BY qtd DESC LIMIT 10";
        List<Object> parametros = new ArrayList<>();
        adicionarStatus(parametros, filtro);
        adicionarPeriodo(parametros, filtro);
        parametros.addAll(parametrosVaga(idEmpresa, filtro));
        return consultarMapa(sql, parametros);
    }

    // ------------------------------------------------------------ 3. PROCESSOS SELETIVOS

    /** Quantidade de candidaturas por status (INSCRITO, EM_PROCESSO, APROVADO, REPROVADO). */
    public Map<String, Integer> candidaturasPorStatus(int idEmpresa, Filtro filtro) throws SQLException {
        String sql = "SELECT ca.status, COUNT(*) FROM candidatura ca "
                + "JOIN vaga v ON v.id = ca.id_vaga WHERE" + filtroVaga() + filtroStatus()
                + filtroPeriodo("ca.data_inscricao") + "GROUP BY ca.status";
        List<Object> parametros = parametrosVaga(idEmpresa, filtro);
        adicionarStatus(parametros, filtro);
        adicionarPeriodo(parametros, filtro);
        return consultarMapa(sql, parametros);
    }

    /** Quantidade de entrevistas por status (AGENDADA, REALIZADA, CANCELADA). */
    public Map<String, Integer> entrevistasPorStatus(int idEmpresa, Filtro filtro) throws SQLException {
        String sql = "SELECT e.status, COUNT(*) FROM entrevista e "
                + "JOIN candidatura ca ON ca.id = e.id_candidatura "
                + "JOIN vaga v ON v.id = ca.id_vaga WHERE" + filtroVaga() + filtroStatus()
                + filtroPeriodo("e.data_hora") + "GROUP BY e.status";
        List<Object> parametros = parametrosVaga(idEmpresa, filtro);
        adicionarStatus(parametros, filtro);
        adicionarPeriodo(parametros, filtro);
        return consultarMapa(sql, parametros);
    }
}
