/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package jsoftware.com.jblue.model.service;

import java.sql.SQLException;
import jsoftware.com.jblue.model.abst.AbstractService;
import jsoftware.com.jblue.model.dto.TransactionHistoryDTO;
import jsoftware.com.jblue.model.dto.wrp.PaymentConceptWrapperDTO;
import jsoftware.com.jblue.model.exp.ServiceException;
import jsoftware.com.jblue.model.exp.SystemException;
import jsoftware.com.jblue.sys.SystemSession;
import jsoftware.com.jblue.utils.platf.FuncLogs;
import jsoftware.com.jpaymentlib.model.dto.PaymentConceptDTO;
import jsoftware.com.jpaymentlib.model.dto.PaymentImportDTO;
import jsoftware.com.jpaymentlib.model.service.PaymentConceptService;
import jsoftware.com.jpaymentlib.model.service.PaymentImportService;
import jsoftware.com.jutil.db.JDBConnection;

/**
 *
 * @author juanp
 */
public class ConceptService extends AbstractService {

    private static final long serialVersionUID = 1L;

    private final PaymentConceptService concept_dao;
    private final PaymentImportService imports_dao;
    private final SystemSessionService ss_service;
    private final TransactionHistoryService transaction_service;

    public ConceptService(boolean dev_flag, String process_name) {
        super(dev_flag, process_name);
        this.concept_dao = new PaymentConceptService(dev_flag, process_name);
        this.imports_dao = new PaymentImportService(dev_flag, process_name);
        this.ss_service = new SystemSessionService(dev_flag, process_name);
        this.transaction_service = new TransactionHistoryService(dev_flag, process_name);
    }

    public boolean save(JDBConnection connection, SystemSession ss, PaymentConceptWrapperDTO dto) {
        boolean res = false;
        TransactionHistoryDTO transaction = dto.getTransaction();
        transaction = ss.getTransactionHistoryDTO(transaction);

        try {
            ss_service.valid(connection, ss);
            //RASTRO DE UN MOVIMIENTO TRANSACCIONAL
            res = transaction_service.insert(connection, ss, transaction);
            if (!res) {
                returnMessageError(1, "INICIO DE TRANSACCION CORRUPTO");
            }
            int final_office = ss.getCurrent_instance().getOffice_id();
            int final_employee = ss.getCurrentEmployee().getId();
            //INICIO DE LA TRANSACCION
            connection.setAutoCommit(false);
            PaymentConceptDTO concept = dto.getConcept();
            concept.setOffice_id(final_office);
            concept.setLast_employee_update(final_employee);

            //REGISTRO DE CONCEPTO
            res = concept_dao.save(connection, ss, concept, transaction.getId());
            if (!res) {
                rollback(connection);
                return returnMessageError(1, "REGISTRO DE CONCEPTO CORRUPTO");
            }
            //REGISTRO DE IMPORTES
            PaymentImportDTO imports = dto.getImports();
            imports.setLast_employee_update(final_employee);
            imports.setOffice_id(final_office);
            res = imports_dao.save(connection, ss, imports);
            if (!res) {
                rollback(connection);
                return returnMessageError(2, "REGISTRO DE IMPORTES CORRUPTO");
            }
            res = true;
            commit(connection);
        } catch (SQLException ex) {
            rollback(connection);
            res = returnMessageError(ex.getErrorCode(), ex.getMessage());
            FuncLogs.log(getClass(), ex, process_name, "save", ex.getMessage());
        } catch (SystemException | ServiceException ex) {
            rollback(connection);
            res = returnMessageError(ex.getErrorCode(), ex.getUserMessage());
            FuncLogs.log(getClass(), ex, process_name, "save", ex.getMessage());
        } finally {
            connection.setAutoCommit(true);
        }
        //CONFIRMACION DE QUE LA TRANSACCION SALIO CORRECTA
        try {
            transaction_service.update(connection, ss, transaction);
        } catch (SQLException ex) {
            res = returnMessageError(ex.getErrorCode(), ex.getMessage());
            FuncLogs.log(getClass(), ex, process_name, "save", ex.getMessage());
        } catch (ServiceException ex) {
            res = returnMessageError(ex.getErrorCode(), ex.getUserMessage());
            FuncLogs.log(getClass(), ex, process_name, "save", ex.getMessage());
        } finally {
            connection.setAutoCommit(true);
        }
        return res;
    }

}
