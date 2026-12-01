/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.swing.table.DefaultTableModel;



/**
 *
 * @author f3l1p3
 */
public class CandidaturaDao {
    // Salvar uma candidatura
    public boolean candidatar(int idCandidato, int idVaga) {

        ConexaoBanco conexaoBanco = new ConexaoBanco();

        if (!conexaoBanco.conectar()) {
            return false;
        }

        String sql = "INSERT INTO candidatura (id_candidato, id_vaga) VALUES (?, ?)";

        try {
            Connection conexao = conexaoBanco.getConnection();

            PreparedStatement comando = conexao.prepareStatement(sql);

            comando.setInt(1, idCandidato);
            comando.setInt(2, idVaga);

            comando.executeUpdate();

            comando.close();
            conexao.close();

            return true;

        } catch (SQLException erro) {
            System.out.println("Erro ao realizar candidatura: " + erro.getMessage());
            return false;
        }
    }

    // Listar candidaturas do candidato
    public DefaultTableModel listarCandidaturas(int idCandidato) {

        DefaultTableModel modelo = new DefaultTableModel();

        modelo.addColumn("Empresa");
        modelo.addColumn("Cargo");
        modelo.addColumn("Status");
        modelo.addColumn("Data da Candidatura");

        ConexaoBanco conexaoBanco = new ConexaoBanco();

        if (!conexaoBanco.conectar()) {
            return modelo;
        }

        String sql = "SELECT empresa.nome_fantasia, vaga.titulo, "
                + "candidatura.status, candidatura.data_candidatura "
                + "FROM candidatura "
                + "INNER JOIN vaga ON candidatura.id_vaga = vaga.id_vaga "
                + "INNER JOIN empresa ON vaga.id_empresa = empresa.id_empresa "
                + "WHERE candidatura.id_candidato = ?";

        try {
            Connection conexao = conexaoBanco.getConnection();

            PreparedStatement comando = conexao.prepareStatement(sql);

            comando.setInt(1, idCandidato);

            ResultSet resultado = comando.executeQuery();

            while (resultado.next()) {

                modelo.addRow(new Object[]{
                    resultado.getString("nome_fantasia"),
                    resultado.getString("titulo"),
                    resultado.getString("status"),
                    resultado.getTimestamp("data_candidatura")
                });
            }

            resultado.close();
            comando.close();
            conexao.close();

        } catch (SQLException erro) {
            System.out.println("Erro ao listar candidaturas: " + erro.getMessage());
        }

        return modelo;
    }
}