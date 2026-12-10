/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package jsoftware.com.jblue.controllers.viewc;

import java.awt.event.ActionEvent;
import java.sql.SQLException;
import javax.swing.JOptionPane;
import jsoftware.com.jblue.controllers.compc.FormController;
import jsoftware.com.jblue.model.dto.wrp.ProgramHistoryWrapperDTO;
import jsoftware.com.jblue.model.factories.ConnectionFactory;
import jsoftware.com.jblue.model.service.ProgramHistoryService;
import jsoftware.com.jblue.sys.SystemSession;
import jsoftware.com.jblue.views.framework.AbstractModuleView;
import jsoftware.com.jblue.views.mod.com.ProgramHistoryView;
import jsoftware.com.jblue.views.mod.pro.ProgramHistoryProcess;
import jsoftware.com.jutil.db.JDBConnection;

/**
 *
 * @author juanp
 */
public class ProgramHistoryController extends FormController {

    private static final long serialVersionUID = 1L;

    private final ProgramHistoryProcess view;
    private final ProgramHistoryService service;

    public ProgramHistoryController(ProgramHistoryProcess view) {
        this.view = view;
        this.service = new ProgramHistoryService(false, view.getProcessName());
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        switch (e.getActionCommand()) {
            case "search" ->
                search();
            case "next" ->
                next();
            case "previous" ->
                previous();
            default ->
                JOptionPane.showMessageDialog(view, "COMANDO NO DISPONIBLE");
        }
    }

    private void search() {
        System.out.println("carga de movimientos");
        try (JDBConnection connection = ConnectionFactory.getIntance().getMainConnection()) {
            ProgramHistoryView get = (ProgramHistoryView) view.getViews().get(0);
            SystemSession ss = SystemSession.getInstancia();
            boolean build = service.build(connection, ss, view.getDtoWrapper(), get.getObject_table());
            if (!build || service.isError()) {
                returnMessage(view, service.getUserMessage(), false);
            }

        } catch (SQLException ex) {
            System.getLogger(ProgramHistoryController.class.getName()).log(System.Logger.Level.ERROR, (String) null, ex);
        }
    }

    private void next() {
        ProgramHistoryWrapperDTO dtoWrapper = view.getDtoWrapper();

    }

    private void previous() {
        throw new UnsupportedOperationException("Not supported yet."); // Generated from nbfs://nbhost/SystemFileSystem/Templates/Classes/Code/GeneratedMethodBody
    }

}
