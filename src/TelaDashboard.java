import dao.DashboardDao;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.geom.Ellipse2D;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.labels.StandardCategoryItemLabelGenerator;
import org.jfree.chart.labels.StandardPieSectionLabelGenerator;
import org.jfree.chart.plot.CategoryPlot;
import org.jfree.chart.plot.PiePlot;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.chart.plot.RingPlot;
import org.jfree.chart.renderer.category.BarRenderer;
import org.jfree.chart.renderer.category.LineAndShapeRenderer;
import org.jfree.chart.renderer.category.StandardBarPainter;
import org.jfree.data.category.DefaultCategoryDataset;
import org.jfree.data.general.DefaultPieDataset;

/**
 * DASHBOARD DA EMPRESA
 *
 * - Filtros: mês, ano, vaga e status do candidato.
 * - 8 cartões, 6 gráficos JFreeChart (ChartPanel) e 1 tabela, todos alimentados por consultas SQL.
 * - As consultas rodam em um SwingWorker (fora da tela) enquanto a JProgressBar aparece.
 */
public class TelaDashboard extends JFrame {

    // cores do DevJobs
    private static final Color AZUL = new Color(19, 81, 180);
    private static final Color AZUL_ESCURO = new Color(12, 50, 111);
    private static final Color FUNDO = new Color(246, 248, 252);
    private static final Color BORDA = new Color(224, 231, 240);
    private static final Color CINZA = new Color(100, 100, 100);
    private static final Color[] CORES = {
        new Color(0x2a78d6), new Color(0xeb6834), new Color(0x1baf7a), new Color(0xeda100)
    };
    private static final String[] MESES = {"Jan", "Fev", "Mar", "Abr", "Mai", "Jun",
        "Jul", "Ago", "Set", "Out", "Nov", "Dez"};
    private static final String[] MESES_NOME = {"Janeiro", "Fevereiro", "Março", "Abril", "Maio",
        "Junho", "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"};
    private static final String[] STATUS_CODIGO = {"", "INSCRITO", "EM_PROCESSO", "APROVADO", "REPROVADO"};
    private static final String[] STATUS_NOME = {"Todos", "Inscrito", "Em processo", "Aprovado", "Reprovado"};

    private final DashboardDao dao = new DashboardDao();
    private final int idEmpresa;
    private final List<Integer> idsVagas = new ArrayList<>();
    private boolean carregandoFiltros;

    // filtros
    private final JComboBox<String> comboMes = new JComboBox<>();
    private final JComboBox<String> comboAno = new JComboBox<>();
    private final JComboBox<String> comboVaga = new JComboBox<>();
    private final JComboBox<String> comboStatus = new JComboBox<>(STATUS_NOME);
    private final JButton botaoLimpar = new JButton("Limpar filtros");
    private final JProgressBar barraProgresso = new JProgressBar();
    private final JLabel textoStatus = new JLabel(" ");
    private final JLabel textoEmpresa = new JLabel(" ");

    // cartões (o valor é o JLabel)
    private final JLabel valorTotalVagas = new JLabel("-");
    private final JLabel valorVagasAbertas = new JLabel("-");
    private final JLabel valorVagasEncerradas = new JLabel("-");
    private final JLabel valorTempoMedio = new JLabel("-");
    private final JLabel valorCandidatos = new JLabel("-");
    private final JLabel valorEmProcesso = new JLabel("-");
    private final JLabel valorEntrevistas = new JLabel("-");
    private final JLabel valorAprovados = new JLabel("-");

    // gráficos
    private final ChartPanel graficoVagasStatus = new ChartPanel(null);
    private final ChartPanel graficoVagasAno = new ChartPanel(null);
    private final ChartPanel graficoPorMes = new ChartPanel(null);
    private final ChartPanel graficoPorVaga = new ChartPanel(null);
    private final ChartPanel graficoSituacao = new ChartPanel(null);
    private final ChartPanel graficoEntrevistas = new ChartPanel(null);
    private final JLabel tituloGraficoMes = new JLabel("Candidaturas por mês");

    // tabela
    private final DefaultTableModel modeloTabela = new DefaultTableModel(
            new String[]{"Vaga", "Área", "Status", "Abertura", "Encerramento", "Dias disponível", "Inscritos"}, 0) {
        @Override
        public boolean isCellEditable(int linha, int coluna) {
            return false;
        }
    };

    // tudo que as consultas devolvem
    private static class Dados {
        double[] resumoVagas;
        Map<String, Integer> vagasPorAno;
        List<Object[]> tempoVagas;
        int totalCandidatos;
        Map<String, Integer> porMes;
        Map<String, Integer> porVaga;
        Map<String, Integer> porStatus;
        Map<String, Integer> entrevistas;
    }

    public TelaDashboard() {
        this(1);
    }

    public TelaDashboard(int idEmpresa) {
        this.idEmpresa = idEmpresa;
        montarTela();
        if (carregarFiltros()) {
            atualizar();
        }
    }

    // =====================================================================
    // MONTAGEM DA TELA
    // =====================================================================

    private void montarTela() {
        setTitle("DevJobs - Dashboard da Empresa");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1250, 850);
        setLocationRelativeTo(null);

        JPanel topo = new JPanel(new BorderLayout());
        topo.add(criarCabecalho(), BorderLayout.NORTH);
        topo.add(criarFiltros(), BorderLayout.SOUTH);

        // conteúdo com rolagem
        JPanel conteudo = new JPanel(new GridBagLayout());
        conteudo.setBackground(FUNDO);
        conteudo.setBorder(BorderFactory.createEmptyBorder(10, 16, 16, 16));
        int linha = 0;

        // 1. VAGAS
        linha = adicionar(conteudo, criarTitulo("1. Vagas"), linha);
        linha = adicionar(conteudo, criarLinha(
                criarCartao("Total de vagas", valorTotalVagas, AZUL),
                criarCartao("Vagas abertas", valorVagasAbertas, CORES[0]),
                criarCartao("Vagas encerradas", valorVagasEncerradas, CORES[1]),
                criarCartao("Tempo médio disponível", valorTempoMedio, AZUL)), linha);
        linha = adicionar(conteudo, criarLinha(
                criarQuadro(new JLabel("Vagas abertas e encerradas"), graficoVagasStatus),
                criarQuadro(new JLabel("Vagas cadastradas por ano"), graficoVagasAno)), linha);
        JTable tabela = new JTable(modeloTabela);
        tabela.setRowHeight(24);
        tabela.setAutoCreateRowSorter(true);
        JScrollPane rolagemTabela = new JScrollPane(tabela);
        rolagemTabela.setPreferredSize(new Dimension(400, 200));
        linha = adicionar(conteudo, criarQuadro(new JLabel("Tempo que cada vaga está disponível"), rolagemTabela), linha);

        // 2. CANDIDATOS
        linha = adicionar(conteudo, criarTitulo("2. Candidatos"), linha);
        linha = adicionar(conteudo, criarLinha(
                criarQuadro(tituloGraficoMes, graficoPorMes),
                criarQuadro(new JLabel("Candidaturas por vaga (top 10)"), graficoPorVaga)), linha);

        // 3. PROCESSOS SELETIVOS
        linha = adicionar(conteudo, criarTitulo("3. Processos seletivos"), linha);
        linha = adicionar(conteudo, criarLinha(
                criarCartao("Candidatos inscritos", valorCandidatos, AZUL),
                criarCartao("Em processo seletivo", valorEmProcesso, CORES[1]),
                criarCartao("Entrevistas agendadas", valorEntrevistas, AZUL),
                criarCartao("Candidatos aprovados", valorAprovados, CORES[2])), linha);
        linha = adicionar(conteudo, criarLinha(
                criarQuadro(new JLabel("Situação dos candidatos"), graficoSituacao),
                criarQuadro(new JLabel("Entrevistas"), graficoEntrevistas)), linha);

        // espaço vazio no final, para o conteúdo ficar no topo
        GridBagConstraints fim = new GridBagConstraints();
        fim.gridy = linha;
        fim.weighty = 1;
        conteudo.add(Box.createGlue(), fim);

        JScrollPane rolagem = new JScrollPane(conteudo);
        rolagem.setBorder(null);
        rolagem.getVerticalScrollBar().setUnitIncrement(18);

        add(topo, BorderLayout.NORTH);
        add(rolagem, BorderLayout.CENTER);
    }

    private JPanel criarCabecalho() {
        JPanel cabecalho = new JPanel(new BorderLayout());
        cabecalho.setBackground(AZUL_ESCURO);
        cabecalho.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 20));

        JLabel titulo = new JLabel("DevJobs  |  Dashboard da empresa");
        titulo.setFont(new Font("SansSerif", Font.BOLD, 22));
        titulo.setForeground(Color.WHITE);
        textoEmpresa.setFont(new Font("SansSerif", Font.PLAIN, 14));
        textoEmpresa.setForeground(new Color(205, 220, 242));

        cabecalho.add(titulo, BorderLayout.WEST);
        cabecalho.add(textoEmpresa, BorderLayout.EAST);
        return cabecalho;
    }

    private JPanel criarFiltros() {
        comboMes.addItem("Todos");
        for (String nomeMes : MESES_NOME) {
            comboMes.addItem(nomeMes);
        }
        comboVaga.setPrototypeDisplayValue("Desenvolvedor Back-end Java Pleno");
        barraProgresso.setIndeterminate(true);
        barraProgresso.setVisible(false);

        // qualquer filtro alterado já atualiza o dashboard
        for (JComboBox<String> combo : List.of(comboMes, comboAno, comboVaga, comboStatus)) {
            combo.addActionListener(evento -> {
                if (!carregandoFiltros) {
                    atualizar();
                }
            });
        }
        botaoLimpar.addActionListener(evento -> limparFiltros());

        JPanel filtros = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 10));
        filtros.setBackground(Color.WHITE);
        filtros.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BORDA));
        filtros.add(new JLabel("Mês:"));
        filtros.add(comboMes);
        filtros.add(new JLabel("Ano:"));
        filtros.add(comboAno);
        filtros.add(new JLabel("Vaga:"));
        filtros.add(comboVaga);
        filtros.add(new JLabel("Status do candidato:"));
        filtros.add(comboStatus);
        filtros.add(botaoLimpar);
        filtros.add(barraProgresso);
        filtros.add(textoStatus);
        return filtros;
    }

    // título de seção
    private JLabel criarTitulo(String texto) {
        JLabel rotulo = new JLabel(texto);
        rotulo.setFont(new Font("SansSerif", Font.BOLD, 18));
        rotulo.setForeground(AZUL_ESCURO);
        rotulo.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
        return rotulo;
    }

    // cartão com um número em destaque e uma faixa colorida à esquerda
    private JPanel criarCartao(String titulo, JLabel valor, Color cor) {
        JLabel textoTitulo = new JLabel(titulo);
        textoTitulo.setForeground(CINZA);
        valor.setFont(new Font("SansSerif", Font.BOLD, 28));
        valor.setForeground(AZUL_ESCURO);

        JPanel cartao = new JPanel(new BorderLayout(0, 4));
        cartao.setBackground(Color.WHITE);
        cartao.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(BORDA),
                        BorderFactory.createMatteBorder(0, 5, 0, 0, cor)),
                BorderFactory.createEmptyBorder(10, 14, 10, 10)));
        cartao.add(textoTitulo, BorderLayout.NORTH);
        cartao.add(valor, BorderLayout.CENTER);
        return cartao;
    }

    // quadro branco com título e um gráfico ou tabela dentro
    private JPanel criarQuadro(JLabel titulo, JComponent corpo) {
        titulo.setFont(new Font("SansSerif", Font.BOLD, 14));
        if (corpo instanceof ChartPanel) {
            ChartPanel painelGrafico = (ChartPanel) corpo;
            painelGrafico.setPreferredSize(new Dimension(400, 260));
            painelGrafico.setMouseZoomable(false);
        }
        JPanel quadro = new JPanel(new BorderLayout(0, 8));
        quadro.setBackground(Color.WHITE);
        quadro.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDA),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        quadro.add(titulo, BorderLayout.NORTH);
        quadro.add(corpo, BorderLayout.CENTER);
        return quadro;
    }

    // vários componentes lado a lado
    private JPanel criarLinha(JComponent... itens) {
        JPanel painel = new JPanel(new GridLayout(1, itens.length, 12, 0));
        painel.setOpaque(false);
        for (JComponent componente : itens) {
            painel.add(componente);
        }
        return painel;
    }

    private int adicionar(JPanel conteudo, JComponent componente, int linha) {
        GridBagConstraints posicao = new GridBagConstraints();
        posicao.gridx = 0;
        posicao.gridy = linha;
        posicao.weightx = 1;
        posicao.fill = GridBagConstraints.HORIZONTAL;
        posicao.insets = new Insets(0, 0, 12, 0);
        conteudo.add(componente, posicao);
        return linha + 1;
    }

    // =====================================================================
    // DADOS
    // =====================================================================

    private boolean carregarFiltros() {
        carregandoFiltros = true;
        try {
            textoEmpresa.setText(dao.nomeEmpresa(idEmpresa));
            comboAno.addItem("Todos");
            for (int ano : dao.listarAnos(idEmpresa)) {
                comboAno.addItem(String.valueOf(ano));
            }
            comboVaga.addItem("Todas");
            for (String[] vaga : dao.listarVagas(idEmpresa)) {
                idsVagas.add(Integer.parseInt(vaga[0]));
                comboVaga.addItem(vaga[1]);
            }
            return true;
        } catch (SQLException erro) {
            textoStatus.setText("Erro ao carregar filtros: " + erro.getMessage());
            return false;
        } finally {
            carregandoFiltros = false;
        }
    }

    private void limparFiltros() {
        carregandoFiltros = true;
        comboMes.setSelectedIndex(0);
        comboAno.setSelectedIndex(0);
        comboVaga.setSelectedIndex(0);
        comboStatus.setSelectedIndex(0);
        carregandoFiltros = false;
        atualizar();
    }

    private DashboardDao.Filtro filtroAtual() {
        DashboardDao.Filtro filtro = new DashboardDao.Filtro();
        filtro.mes = comboMes.getSelectedIndex(); // 0 = todos, 1 = janeiro...
        filtro.ano = comboAno.getSelectedIndex() <= 0 ? 0 : Integer.parseInt((String) comboAno.getSelectedItem());
        filtro.idVaga = comboVaga.getSelectedIndex() <= 0 ? 0 : idsVagas.get(comboVaga.getSelectedIndex() - 1);
        filtro.statusCandidato = STATUS_CODIGO[comboStatus.getSelectedIndex()];
        return filtro;
    }

    // roda as consultas em segundo plano (SwingWorker) para a tela não travar
    private void atualizar() {
        final DashboardDao.Filtro filtro = filtroAtual();
        final int anoMensal = filtro.ano == 0 ? LocalDate.now().getYear() : filtro.ano;

        barraProgresso.setVisible(true);
        textoStatus.setText("Carregando...");

        new SwingWorker<Dados, Void>() {
            @Override
            protected Dados doInBackground() throws Exception {
                Dados dados = new Dados();
                dados.resumoVagas = dao.resumoVagas(idEmpresa, filtro);
                dados.vagasPorAno = dao.vagasPorAno(idEmpresa, filtro);
                dados.tempoVagas = dao.tempoDasVagas(idEmpresa, filtro);
                dados.totalCandidatos = dao.totalCandidatos(idEmpresa, filtro);
                dados.porMes = dao.candidaturasPorMes(idEmpresa, filtro, anoMensal);
                dados.porVaga = dao.candidaturasPorVaga(idEmpresa, filtro);
                dados.porStatus = dao.candidaturasPorStatus(idEmpresa, filtro);
                dados.entrevistas = dao.entrevistasPorStatus(idEmpresa, filtro);
                return dados;
            }

            @Override
            protected void done() {
                try {
                    mostrar(get(), anoMensal);
                    textoStatus.setText(" ");
                } catch (Exception erro) {
                    Throwable causa = erro.getCause() != null ? erro.getCause() : erro;
                    textoStatus.setText("Erro: " + causa.getMessage());
                }
                barraProgresso.setVisible(false);
            }
        }.execute();
    }

    private void mostrar(Dados dados, int anoMensal) {
        // 1. VAGAS
        int total = (int) dados.resumoVagas[0];
        int abertas = (int) dados.resumoVagas[1];
        int encerradas = (int) dados.resumoVagas[2];
        valorTotalVagas.setText(String.valueOf(total));
        valorVagasAbertas.setText(String.valueOf(abertas));
        valorVagasEncerradas.setText(String.valueOf(encerradas));
        valorTempoMedio.setText(total == 0 ? "-" : Math.round(dados.resumoVagas[3]) + " dias");

        Map<String, Integer> situacaoVagas = new LinkedHashMap<>();
        situacaoVagas.put("Abertas", abertas);
        situacaoVagas.put("Encerradas", encerradas);
        graficoVagasStatus.setChart(criarGraficoRosca(situacaoVagas));
        graficoVagasAno.setChart(criarGraficoBarras(dados.vagasPorAno, false));

        modeloTabela.setRowCount(0);
        for (Object[] linha : dados.tempoVagas) {
            modeloTabela.addRow(linha);
        }

        // 2. CANDIDATOS
        Map<String, Integer> meses = new LinkedHashMap<>();
        for (int i = 1; i <= 12; i++) {
            meses.put(MESES[i - 1], dados.porMes.getOrDefault(String.valueOf(i), 0));
        }
        tituloGraficoMes.setText("Candidaturas por mês em " + anoMensal);
        graficoPorMes.setChart(criarGraficoLinha(meses));
        graficoPorVaga.setChart(criarGraficoBarras(dados.porVaga, true));

        // 3. PROCESSOS SELETIVOS
        valorCandidatos.setText(String.valueOf(dados.totalCandidatos));
        valorEmProcesso.setText(String.valueOf(dados.porStatus.getOrDefault("EM_PROCESSO", 0)));
        valorEntrevistas.setText(String.valueOf(dados.entrevistas.getOrDefault("AGENDADA", 0)));
        valorAprovados.setText(String.valueOf(dados.porStatus.getOrDefault("APROVADO", 0)));

        Map<String, Integer> situacao = new LinkedHashMap<>();
        situacao.put("Inscrito", dados.porStatus.getOrDefault("INSCRITO", 0));
        situacao.put("Em processo", dados.porStatus.getOrDefault("EM_PROCESSO", 0));
        situacao.put("Aprovado", dados.porStatus.getOrDefault("APROVADO", 0));
        situacao.put("Reprovado", dados.porStatus.getOrDefault("REPROVADO", 0));
        graficoSituacao.setChart(criarGraficoRosca(situacao));

        Map<String, Integer> entrevistas = new LinkedHashMap<>();
        entrevistas.put("Agendadas", dados.entrevistas.getOrDefault("AGENDADA", 0));
        entrevistas.put("Realizadas", dados.entrevistas.getOrDefault("REALIZADA", 0));
        entrevistas.put("Canceladas", dados.entrevistas.getOrDefault("CANCELADA", 0));
        graficoEntrevistas.setChart(criarGraficoBarras(entrevistas, false));
    }

    // =====================================================================
    // GRÁFICOS JFREECHART
    // =====================================================================

    @SuppressWarnings({"unchecked", "rawtypes"})
    private JFreeChart criarGraficoRosca(Map<String, Integer> valores) {
        DefaultPieDataset<String> dados = new DefaultPieDataset<>();
        for (Map.Entry<String, Integer> item : valores.entrySet()) {
            dados.setValue(item.getKey(), item.getValue());
        }

        JFreeChart grafico = ChartFactory.createRingChart(null, dados, true, true, false);
        RingPlot areaGrafico = (RingPlot) grafico.getPlot();
        areaGrafico.setBackgroundPaint(Color.WHITE);
        areaGrafico.setOutlineVisible(false);
        areaGrafico.setShadowPaint(null);
        areaGrafico.setSectionDepth(0.35);
        areaGrafico.setSeparatorsVisible(false);
        areaGrafico.setIgnoreZeroValues(true);
        areaGrafico.setNoDataMessage("Sem dados");
        areaGrafico.setLabelGenerator(null); // os valores aparecem na legenda
        areaGrafico.setLegendLabelGenerator(new StandardPieSectionLabelGenerator("{0}: {1} ({2})"));
        grafico.getLegend().setFrame(org.jfree.chart.block.BlockBorder.NONE);

        int i = 0;
        for (String nome : valores.keySet()) {
            areaGrafico.setSectionPaint(nome, CORES[i++ % CORES.length]);
        }
        return grafico;
    }

    private JFreeChart criarGraficoBarras(Map<String, Integer> valores, boolean horizontal) {
        DefaultCategoryDataset dados = new DefaultCategoryDataset();
        for (Map.Entry<String, Integer> item : valores.entrySet()) {
            dados.addValue(item.getValue(), "Quantidade", item.getKey());
        }

        PlotOrientation orientacao = horizontal ? PlotOrientation.HORIZONTAL : PlotOrientation.VERTICAL;
        JFreeChart grafico = ChartFactory.createBarChart(null, null, null, dados, orientacao, false, true, false);
        CategoryPlot areaGrafico = aplicarEstilo(grafico);

        BarRenderer barras = (BarRenderer) areaGrafico.getRenderer();
        barras.setBarPainter(new StandardBarPainter());
        barras.setShadowVisible(false);
        barras.setSeriesPaint(0, AZUL);
        barras.setMaximumBarWidth(0.12);
        barras.setDefaultItemLabelsVisible(true);
        barras.setDefaultItemLabelGenerator(new StandardCategoryItemLabelGenerator());
        if (horizontal) {
            areaGrafico.getDomainAxis().setMaximumCategoryLabelWidthRatio(0.45f); // mais espaço para o nome da vaga
        }
        return grafico;
    }

    private JFreeChart criarGraficoLinha(Map<String, Integer> valores) {
        DefaultCategoryDataset dados = new DefaultCategoryDataset();
        for (Map.Entry<String, Integer> item : valores.entrySet()) {
            dados.addValue(item.getValue(), "Candidaturas", item.getKey());
        }

        JFreeChart grafico = ChartFactory.createLineChart(null, null, null, dados,
                PlotOrientation.VERTICAL, false, true, false);
        CategoryPlot areaGrafico = aplicarEstilo(grafico);

        LineAndShapeRenderer linha = (LineAndShapeRenderer) areaGrafico.getRenderer();
        linha.setSeriesPaint(0, AZUL);
        linha.setSeriesStroke(0, new BasicStroke(2.5f));
        linha.setSeriesShapesVisible(0, true);
        linha.setSeriesShape(0, new Ellipse2D.Double(-4, -4, 8, 8));
        linha.setDefaultItemLabelsVisible(true);
        linha.setDefaultItemLabelGenerator(new StandardCategoryItemLabelGenerator());
        return grafico;
    }

    // visual comum dos gráficos de barras e de linha
    private CategoryPlot aplicarEstilo(JFreeChart grafico) {
        CategoryPlot areaGrafico = grafico.getCategoryPlot();
        areaGrafico.setBackgroundPaint(Color.WHITE);
        areaGrafico.setOutlineVisible(false);
        areaGrafico.setRangeGridlinePaint(BORDA);
        areaGrafico.setNoDataMessage("Sem dados");

        NumberAxis eixo = (NumberAxis) areaGrafico.getRangeAxis();
        eixo.setStandardTickUnits(NumberAxis.createIntegerTickUnits()); // só números inteiros
        eixo.setUpperMargin(0.15);
        return areaGrafico;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new TelaDashboard(1).setVisible(true));
    }
}
