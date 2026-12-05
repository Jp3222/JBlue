/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package jsoftware.com.jblue.controllers.viewc;

import java.sql.SQLException;
import jsoftware.com.jblue.controllers.compc.FormController;
import jsoftware.com.jblue.model.factories.ConnectionFactory;
import jsoftware.com.jblue.model.service.ConceptService;
import jsoftware.com.jblue.sys.SystemSession;
import jsoftware.com.jblue.views.mod.pro.PaymentConceptProcess;
import jsoftware.com.jutil.db.JDBConnection;

/**
 *
 * @author juanp
 */
public class PaymentConceptController extends FormController {

    private final ConceptService service;
    private PaymentConceptProcess view;

    public PaymentConceptController() {
        this.service = new ConceptService(true, PaymentConceptController.class.getName());
    }

    private static final long serialVersionUID = 1L;

    @Override
    public void save() {
        try (JDBConnection connection = ConnectionFactory.getIntance().getMainConnection()) {
            SystemSession ss = SystemSession.getInstancia();
            boolean save = service.save(connection, ss, view.getDtoWrapper());
            if (!save) {
                returnMessage(view, false);
                return;
            }
            returnMessage(view, true);
        } catch (SQLException ex) {
            System.getLogger(PaymentConceptController.class.getName()).log(System.Logger.Level.ERROR, (String) null, ex);
        }
    }

    public void setView(PaymentConceptProcess model) {
        super.setView(model); // Generated from nbfs://nbhost/SystemFileSystem/Templates/Classes/Code/OverriddenMethodBody
        this.view = new PaymentConceptProcess();
    }

}
