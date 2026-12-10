package jsoftware.com.jblue.model.service;

import java.io.Serializable;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import jsoftware.com.jblue.model.abst.AbstractService;
import jsoftware.com.jblue.model.constants.Const;
import jsoftware.com.jblue.model.dao.ProcessDAO;
import jsoftware.com.jblue.model.dao.ProcessWaterIntakeUserDAO;
import jsoftware.com.jblue.model.dao.SequenceDAO;
import jsoftware.com.jblue.model.dto.AddressDTO;
import jsoftware.com.jblue.model.dto.DocumentRecordDTO;
import jsoftware.com.jblue.model.dto.ProcessDTO;
import jsoftware.com.jblue.model.dto.ProcessWaterIntakeUserDTO;
import jsoftware.com.jblue.model.dto.TransactionHistoryDTO;
import jsoftware.com.jblue.model.dto.UserDTO;
import jsoftware.com.jblue.model.dto.UserDocumentationDTO;
import jsoftware.com.jblue.model.dto.WaterIntakeDTO;
import jsoftware.com.jblue.model.dto.WaterIntakeTypeDTO;
import jsoftware.com.jblue.model.dto.WaterIntakeUserDTO;
import jsoftware.com.jblue.model.dto.wrp.ProcessWrapperDTO;
import jsoftware.com.jblue.model.exp.DataAccesObjectException;
import jsoftware.com.jblue.model.exp.ServiceException;
import jsoftware.com.jblue.model.exp.imp.CorruptUpdateException;
import jsoftware.com.jblue.sys.SystemSession;
import jsoftware.com.jblue.utils.platf.FuncLogs;
import jsoftware.com.jpaymentlib.model.dto.PaymentDTO;
import jsoftware.com.jpaymentlib.model.dto.wrp.PaymentWrapper;
import jsoftware.com.jpaymentlib.model.service.PaymentService;
import jsoftware.com.jutil.db.JDBConnection;

/**
 * Servicio encargado de orquestar el flujo secuencial de los trámites de
 * contratación e instalación del servicio de agua potable.
 *
 * @author juanp
 * @since 2026-07-11
 */
public class ProcessService extends AbstractService implements Serializable {

    private static final long serialVersionUID = 1L;

    private final ProcessDAO process_dao;
    private final ProcessWaterIntakeUserDAO pro_dao;
    private final SequenceDAO sequence_dao;
    private final UserService user_service;
    private final AddressService address_service;
    private final UserDocumentationService documentation_service;
    private final DocumentRecordService document_record_service;
    private final WaterIntakeUserService water_intake_service;
    private final PaymentService payment_service;
    private final SystemSessionService ss_service;
    private final TransactionHistoryService transaction_service;
    private final HistoryService history_dao;

    public ProcessService(boolean flag_dev, String process_name) {
        super(flag_dev, process_name);
        // CORREGIDO: Inicialización de los DAOs para evitar NullPointerException
        this.process_dao = new ProcessDAO(flag_dev, process_name);
        pro_dao = new ProcessWaterIntakeUserDAO(flag_dev, process_name);
        this.sequence_dao = new SequenceDAO(flag_dev, process_name);
        user_service = new UserService(flag_dev, process_name);
        address_service = new AddressService(flag_dev, process_name);
        documentation_service = new UserDocumentationService(flag_dev, process_name);
        document_record_service = new DocumentRecordService(flag_dev, process_name);
        water_intake_service = new WaterIntakeUserService(flag_dev, process_name);
        payment_service = new PaymentService(flag_dev, process_name);
        ss_service = new SystemSessionService(flag_dev, process_name);
        transaction_service = new TransactionHistoryService(flag_dev, process_name);
        history_dao = new HistoryService(flag_dev, process_name);
    }

    public boolean start(JDBConnection connection, SystemSession ss, ProcessWrapperDTO dto) {
        boolean res = false;
        TransactionHistoryDTO transaction = dto.getTransaction();
        transaction = ss.getTransactionHistoryDTO(transaction);
        int transaccion_id = transaction.getId();
        //1.- SE REGISTRA LA TRANSACCION PARA TENER UN RASTRO DEL MOVIMIENTO
        try {
            res = transaction_service.insert(connection, ss, transaction);
            if (!res || transaction_service.isError()) {
                return returnMessageError(transaction_service.getErrorCode(), transaction_service.getUserMessage());
            }
        } catch (SQLException ex) {
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getMessage());
        } catch (ServiceException ex) {
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getErrorCode(), ex.getMessage());
        }
        //CONSTANTES DE AUDITORIA
        int final_employee_id = ss.getCurrentEmployee().getId();
        int final_committee_id = ss.getCurrent_instance().getCommittee_id();
        int final_office_id = ss.getCurrent_instance().getOffice_id();
        int final_administration = Integer.parseInt(ss.getCurrentAdministration().getId());
        String final_db_user = ss.getCurrentDbUser();

        try {
            int sequence = sequence_dao.getNextValInt(connection, "TRAMITES");
            // -- -- REGISTRO DE TRAMITE -- -- //
            ProcessDTO process = dto.getProcess();
            process.setSequence(sequence);
            process.setEmployee_start(final_employee_id);
            process.setDate_start(LocalDateTime.now());
            process.setAdministration_start_id(final_administration);
            process.setOffice_id(final_office_id);
            process.setCommittee_id(final_committee_id);
            process.setCurrent_db_user(final_db_user);
            process.setStatus(Const.INDEX_STATUS_INICIADO_10);
            res = process_dao.startProcess(connection, process);
            if (!res) {
                rollback(connection);
                return returnMessageError("NO SE PUDO REGISTRA EL INICIO DEL TRAMITE");
            }
            // -- -- REGISTRO DE USUARIO -- -- //
            UserDTO user = dto.getUser();
            user.setLast_employee_update(final_employee_id);
            user.setOffice_id(final_office_id);
            res = user_service.exist(connection, ss, user);
            if (res) {
                Optional<UserDTO> o = user_service.exist(connection, ss, user.getId());
                if (o.isEmpty()) {
                    rollback(connection);
                    return returnMessageError("ID DEL USUARIO NO CORRESPONDIENTE");
                }
                UserDTO user_old = o.get();
                res = user_service.update(connection, ss, user_old, user, transaccion_id);
                if (!res || user_service.isError()) {
                    rollback(connection);
                    return returnMessageError(user_service.getErrorCode(), user_service.getUserMessage());
                }
            } else {
                res = user_service.save(connection, ss, user, transaccion_id);
                if (!res || user_service.isError()) {
                    rollback(connection);
                    return returnMessageError(user_service.getErrorCode(), user_service.getUserMessage());
                }
            }

            // -- -- REGISTRO DE DIRECCION -- -- //
            AddressDTO address = dto.getAddress();
            address.setEmployee_id(final_employee_id);
            address.setOffice_id(final_office_id);
            address.setStatus(1);
            res = address_service.insert(connection, ss, address, transaccion_id);
            if (!res || address_service.isError()) {
                rollback(connection);
                return returnMessageError(user_service.getErrorCode(), user_service.getUserMessage());
            }

            // -- -- REGISTRO DE DATOS GENERADOS -- -- //
            ProcessWaterIntakeUserDTO process_water_intake_user = dto.getProcess_water_intake_user();
            process_water_intake_user.setProcess_id(process.getId());
            process_water_intake_user.setSequence(process.getSequence());
            process_water_intake_user.setProcess_type(process.getProcess_type());
            process_water_intake_user.setUser_id(user.getId());
            process_water_intake_user.setStatus(process.getStatus());
            process_water_intake_user.setLast_employee_update(process.getLast_employee_update());

            res = pro_dao.insert(connection, process_water_intake_user);
            if (!res) {
                rollback(connection);
                return returnMessageError("NO SE PUDO REGISTRAR LOS DATOS GENERADOS");
            }
            res = true;
            commit(connection);
        } catch (SQLException ex) {
            rollback(connection);
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getMessage());
        } catch (DataAccesObjectException ex) {
            rollback(connection);
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getErrorCode(), ex.getMessage());
        }

        // 3. Cierre de bitácora de transacción (ahora sí alcanzable tras el commit)
        if (res) {
            try {
                boolean txUpdated = transaction_service.update(connection, ss, transaction);
                if (!txUpdated || transaction_service.isError()) {
                    return returnMessageError("USUARIO GUARDADO, PERO ERROR AL ACTUALIZAR LA BITACORA DE TRANSACCION");
                }
            } catch (SQLException ex) {
                FuncLogs.log(getClass(), ex, process_name, "save_tx_update", ex.getMessage());
                return returnMessageError(ex.getMessage());
            } catch (ServiceException ex) {
                FuncLogs.log(getClass(), ex, process_name, "save_tx_update", ex.getMessage());
                return returnMessageError(ex.getErrorCode(), ex.getMessage());
            }
        }
        return res;
    }

    /**
     * PASO 2: VALIDACIÓN DE DOCUMENTOS Modifica el estado del trámite tras la
     * revisión física/digital de requisitos.
     */
    public boolean valid(JDBConnection connection, SystemSession ss, ProcessWrapperDTO dto) {
        boolean res = false;
        TransactionHistoryDTO transaction = dto.getTransaction();
        transaction = ss.getTransactionHistoryDTO(transaction);
        //1.- SE REGISTRA LA TRANSACCION PARA TENER UN RASTRO DEL MOVIMIENTO
        try {
            res = transaction_service.insert(connection, ss, transaction);
            if (!res || transaction_service.isError()) {
                return returnMessageError(transaction_service.getErrorCode(), transaction_service.getUserMessage());
            }
        } catch (SQLException ex) {
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getMessage());
        } catch (ServiceException ex) {
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getErrorCode(), ex.getMessage());
        }

        int transaccion_id = transaction.getId();

        //CONSTANTES DE AUDITORIA
        int final_employee_id = ss.getCurrentEmployee().getId();
        int final_committee_id = ss.getCurrent_instance().getCommittee_id();
        int final_office_id = ss.getCurrent_instance().getOffice_id();
        int final_administration = Integer.parseInt(ss.getCurrentAdministration().getId());
        String final_db_user = ss.getCurrentDbUser();

        try {
            ProcessDTO process = dto.getProcess();
            process.setEmployee_valid(final_employee_id);
            process.setCurrent_db_user(final_db_user);
            process.setLast_employee_update(final_employee_id);
            process_dao.validProcess(connection, process);
            if (!res) {
                rollback(connection);
                return returnMessageError("NO SE PUDO VALIDAR EL TRAMITE");
            }
            DocumentRecordDTO document_record = dto.getDocument_record();
            res = document_record_service.save(connection, document_record);
            if (!res || document_record_service.isError()) {
                return returnMessageError(document_record_service.getErrorCode(), document_record_service.getUserMessage());
            }

            List<UserDocumentationDTO> document_list = dto.getDocument_list();
            res = documentation_service.insert(connection, document_list);
            if (!res || documentation_service.isError()) {
                return returnMessageError(documentation_service.getErrorCode(), documentation_service.getUserMessage());
            }
            ProcessWaterIntakeUserDTO process_water_intake_user = dto.getProcess_water_intake_user();
            process_water_intake_user.setDocument_id(Integer.parseInt(document_record.getId()));
            process_water_intake_user.setLast_employee_update(final_employee_id);
            process_water_intake_user.setStatus(process.getStatus());
            res = pro_dao.documentRegister(connection, process_water_intake_user);
            if (!res) {
                rollback(connection);
                return returnMessageError("NO SE PUDO REGISTRAR LOS DATOS GENERADOS");
            }
            res = true;
            commit(connection);
        } catch (SQLException | CorruptUpdateException ex) {
            rollback(connection);
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getMessage());
        }

        // 3. Cierre de bitácora de transacción (ahora sí alcanzable tras el commit)
        if (res) {
            try {
                boolean txUpdated = transaction_service.update(connection, ss, transaction);
                if (!txUpdated || transaction_service.isError()) {
                    return returnMessageError("USUARIO GUARDADO, PERO ERROR AL ACTUALIZAR LA BITACORA DE TRANSACCION");
                }
            } catch (SQLException ex) {
                FuncLogs.log(getClass(), ex, process_name, "save_tx_update", ex.getMessage());
                return returnMessageError(ex.getMessage());
            } catch (ServiceException ex) {
                FuncLogs.log(getClass(), ex, process_name, "save_tx_update", ex.getMessage());
                return returnMessageError(ex.getErrorCode(), ex.getMessage());
            }
        }
        return res;
    }

    /**
     * PASO 2: VALIDACIÓN DE DOCUMENTOS Modifica el estado del trámite tras la
     * revisión física/digital de requisitos.
     */
    public boolean invalid(JDBConnection connection, SystemSession ss, ProcessWrapperDTO dto) {
        boolean res = false;
        TransactionHistoryDTO transaction = dto.getTransaction();
        transaction = ss.getTransactionHistoryDTO(transaction);
        //1.- SE REGISTRA LA TRANSACCION PARA TENER UN RASTRO DEL MOVIMIENTO
        try {
            res = transaction_service.insert(connection, ss, transaction);
            if (!res || transaction_service.isError()) {
                return returnMessageError(transaction_service.getErrorCode(), transaction_service.getUserMessage());
            }
        } catch (SQLException ex) {
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getMessage());
        } catch (ServiceException ex) {
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getErrorCode(), ex.getMessage());
        }

        int transaccion_id = transaction.getId();

        //CONSTANTES DE AUDITORIA
        int final_employee_id = ss.getCurrentEmployee().getId();
        int final_committee_id = ss.getCurrent_instance().getCommittee_id();
        int final_office_id = ss.getCurrent_instance().getOffice_id();
        int final_administration = Integer.parseInt(ss.getCurrentAdministration().getId());
        String final_db_user = ss.getCurrentDbUser();

        try {
            ProcessDTO process = dto.getProcess();
            process.setEmployee_valid(final_employee_id);
            process.setCurrent_db_user(final_db_user);
            process.setLast_employee_update(final_employee_id);
            process_dao.invalidProcess(connection, process);
            if (!res) {
                rollback(connection);
                return returnMessageError("NO SE PUDO VALIDAR EL TRAMITE");
            }
            ProcessWaterIntakeUserDTO process_water_intake_user = dto.getProcess_water_intake_user();
            process_water_intake_user.setLast_employee_update(final_employee_id);
            process_water_intake_user.setStatus(process.getStatus());
            res = pro_dao.documentRegister(connection, process_water_intake_user);
            if (!res) {
                rollback(connection);
                return returnMessageError("NO SE PUDO REGISTRAR LOS DATOS GENERADOS");
            }
            res = true;
            commit(connection);
        } catch (SQLException | CorruptUpdateException ex) {
            rollback(connection);
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getMessage());
        }

        // 3. Cierre de bitácora de transacción (ahora sí alcanzable tras el commit)
        if (res) {
            try {
                boolean txUpdated = transaction_service.update(connection, ss, transaction);
                if (!txUpdated || transaction_service.isError()) {
                    return returnMessageError("USUARIO GUARDADO, PERO ERROR AL ACTUALIZAR LA BITACORA DE TRANSACCION");
                }
            } catch (SQLException ex) {
                FuncLogs.log(getClass(), ex, process_name, "save_tx_update", ex.getMessage());
                return returnMessageError(ex.getMessage());
            } catch (ServiceException ex) {
                FuncLogs.log(getClass(), ex, process_name, "save_tx_update", ex.getMessage());
                return returnMessageError(ex.getErrorCode(), ex.getMessage());
            }
        }
        return res;
    }

    /**
     * PASO 3: VALIDACIÓN DEL PAGO CASO 1: Pago inmediato (Efectivo/Terminal) ->
     * Pasa directo a Activo. CASO 2: Pago posterior/Transferencia -> Genera
     * línea de captura con vigencia limitada.
     */
    public boolean payment(JDBConnection connection, SystemSession ss, ProcessWrapperDTO dto) {
        boolean res = false;
        TransactionHistoryDTO transaction = dto.getTransaction();
        transaction = ss.getTransactionHistoryDTO(transaction);
        //1.- SE REGISTRA LA TRANSACCION PARA TENER UN RASTRO DEL MOVIMIENTO
        try {
            res = transaction_service.insert(connection, ss, transaction);
            if (!res || transaction_service.isError()) {
                return returnMessageError(transaction_service.getErrorCode(), transaction_service.getUserMessage());
            }
        } catch (SQLException ex) {
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getMessage());
        } catch (ServiceException ex) {
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getErrorCode(), ex.getMessage());
        }

        int transaccion_id = transaction.getId();

        //CONSTANTES DE AUDITORIA
        int final_employee_id = ss.getCurrentEmployee().getId();
        int final_committee_id = ss.getCurrent_instance().getCommittee_id();
        int final_office_id = ss.getCurrent_instance().getOffice_id();
        int final_administration = Integer.parseInt(ss.getCurrentAdministration().getId());
        String final_db_user = ss.getCurrentDbUser();

        try {
            ProcessDTO process = dto.getProcess();
            process.setEmployee_payment(final_employee_id);
            process.setCurrent_db_user(final_db_user);
            process.setLast_employee_update(final_employee_id);
            res = process_dao.paymentProcess(connection, process);
            if (!res) {
                rollback(connection);
                return returnMessageError("NO SE PUDO ACTUALIZAR EL PAGO DEL TRAMITE");
            }

            PaymentWrapper payment_wrp = dto.getPayment_wrp();
            res = payment_service.save(connection, ss, payment_wrp, -1);
            if (!res || payment_service.isError()) {
                rollback(connection);
                return returnMessageError(payment_service.getErrorCode(), payment_service.getUserMessage());
            }
            PaymentDTO payment = payment_wrp.getPayment();

            ProcessWaterIntakeUserDTO process_water_intake_user = dto.getProcess_water_intake_user();
            process_water_intake_user.setPayment_id(payment.getId());
            process_water_intake_user.setLast_employee_update(final_employee_id);
            process_water_intake_user.setStatus(process.getStatus());
            res = pro_dao.paymentRegister(connection, process_water_intake_user);
            if (!res) {
                rollback(connection);
                return returnMessageError("NO SE PUDO REGISTRAR LOS DATOS GENERADOS");
            }
            res = true;
            commit(connection);
        } catch (SQLException | CorruptUpdateException ex) {
            rollback(connection);
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getMessage());
        }

        // 3. Cierre de bitácora de transacción (ahora sí alcanzable tras el commit)
        if (res) {
            try {
                boolean txUpdated = transaction_service.update(connection, ss, transaction);
                if (!txUpdated || transaction_service.isError()) {
                    return returnMessageError("USUARIO GUARDADO, PERO ERROR AL ACTUALIZAR LA BITACORA DE TRANSACCION");
                }
            } catch (SQLException ex) {
                FuncLogs.log(getClass(), ex, process_name, "save_tx_update", ex.getMessage());
                return returnMessageError(ex.getMessage());
            } catch (ServiceException ex) {
                FuncLogs.log(getClass(), ex, process_name, "save_tx_update", ex.getMessage());
                return returnMessageError(ex.getErrorCode(), ex.getMessage());
            }
        }
        return res;
    }

    /**
     * PASO 4: FINALIZACIÓN Cierre formal del trámite en el sistema.
     *
     * @param connection
     * @param ss
     * @param dto
     * @return
     */
    public boolean finalized(JDBConnection connection, SystemSession ss, ProcessWrapperDTO dto) {
        boolean res = false;
        try {
            int status = dto.getPayment_wrp().getPayment().getStatus();
            if (status != 1) {
                return res;
            }
            res = process_dao.finalizeProcess(connection, dto.getProcess());
            if (!res) {
                returnMessageError("EL TRAMITE NO PUDO SER FINALIZADO, POR FALTA DE PAGO");
            }
        } catch (SQLException ex) {
            returnMessageError(ex.getMessage());
            rollback(connection);
            log(ex, "valid");
            res = false;
        }
        return res;
    }

    public boolean mov(JDBConnection connection, SystemSession ss, ProcessWrapperDTO dto) {
        boolean res = false;
        TransactionHistoryDTO transaction = dto.getTransaction();
        transaction = ss.getTransactionHistoryDTO(transaction);
        //1.- SE REGISTRA LA TRANSACCION PARA TENER UN RASTRO DEL MOVIMIENTO
        try {
            res = transaction_service.insert(connection, ss, transaction);
            if (!res || transaction_service.isError()) {
                return returnMessageError(transaction_service.getErrorCode(), transaction_service.getUserMessage());
            }
        } catch (SQLException ex) {
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getMessage());
        } catch (ServiceException ex) {
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getErrorCode(), ex.getMessage());
        }

        int transaccion_id = transaction.getId();

        //CONSTANTES DE AUDITORIA
        int final_employee_id = ss.getCurrentEmployee().getId();
        int final_committee_id = ss.getCurrent_instance().getCommittee_id();
        int final_office_id = ss.getCurrent_instance().getOffice_id();
        int final_administration = Integer.parseInt(ss.getCurrentAdministration().getId());
        String final_db_user = ss.getCurrentDbUser();

        try {
            ProcessDTO process = dto.getProcess();
            process.setEmployee_payment(final_employee_id);
            process.setCurrent_db_user(final_db_user);
            process.setLast_employee_update(final_employee_id);
            res = process_dao.paymentProcess(connection, process);
            if (!res) {
                rollback(connection);
                return returnMessageError("NO SE PUDO ACTUALIZAR EL PAGO DEL TRAMITE");
            }

            UserDTO user = dto.getUser();
            AddressDTO address = dto.getAddress();
            WaterIntakeDTO water_intake = dto.getWater_intake();

            WaterIntakeUserDTO wki_user = dto.getWki_user();

            wki_user.setProcess_id(process.getId());
            wki_user.setEmployee_id(final_employee_id);
            wki_user.setLast_employee_update(final_employee_id);
            wki_user.setUser_id(user.getId());
            wki_user.setUser_name(user.toString());
            wki_user.setUser_type_id(user.getUser_type());
            wki_user.setAddress_id(address.getId());
            wki_user.setIs_consumer(dto.isIs_consumer());
            wki_user.setWater_intake_id(water_intake.getId());
            wki_user.setWater_intake_type_id(water_intake.getWater_intake_type());
            wki_user.setOffice_id(final_office_id);
            wki_user.setFiscal_year(LocalDate.now().getYear());
            wki_user.setLast_month_paid(-1);

            ProcessWaterIntakeUserDTO process_water_intake_user = dto.getProcess_water_intake_user();
            process_water_intake_user.setWater_intake_user_id(wki_user.getId());
            process_water_intake_user.setLast_employee_update(final_employee_id);
            process_water_intake_user.setStatus(process.getStatus());
            res = pro_dao.paymentRegister(connection, process_water_intake_user);
            if (!res) {
                rollback(connection);
                return returnMessageError("NO SE PUDO REGISTRAR LOS DATOS GENERADOS");
            }
            res = true;
            commit(connection);
        } catch (SQLException | CorruptUpdateException ex) {
            rollback(connection);
            FuncLogs.log(getClass(), ex, process_name, "start", ex.getMessage());
            return returnMessageError(ex.getMessage());
        }

        // 3. Cierre de bitácora de transacción (ahora sí alcanzable tras el commit)
        if (res) {
            try {
                boolean txUpdated = transaction_service.update(connection, ss, transaction);
                if (!txUpdated || transaction_service.isError()) {
                    return returnMessageError("USUARIO GUARDADO, PERO ERROR AL ACTUALIZAR LA BITACORA DE TRANSACCION");
                }
            } catch (SQLException ex) {
                FuncLogs.log(getClass(), ex, process_name, "save_tx_update", ex.getMessage());
                return returnMessageError(ex.getMessage());
            } catch (ServiceException ex) {
                FuncLogs.log(getClass(), ex, process_name, "save_tx_update", ex.getMessage());
                return returnMessageError(ex.getErrorCode(), ex.getMessage());
            }
        }
        return res;
    }

    /**
     * PASO 5: IMPRESIÓN DE CONSTANCIA Entrega del documento oficial. Si pasan
     * 30 días, se requiere trámite de reimpresión.
     */
    public boolean print(JDBConnection connection, SystemSession ss, ProcessWrapperDTO dto) {
        return true;
    }

    public boolean exists(JDBConnection c, SystemSession ss, UserDTO user) {
        boolean exist = user_service.exist(c, ss, user);
        if (user_service.isError()) {
            returnMessageError(user_service.getErrorCode(), user_service.getUserMessage());
            return false;
        }
        if (exist) {
            user_service.set(c, user);
        }
        return exist;
    }

    public Optional<ProcessDTO> search(JDBConnection connection, int id) {
        Optional<ProcessDTO> res = Optional.empty();
        try {
            res = process_dao.getProcess(connection, id);
            if (res.isEmpty()) {
                return res;
            }
            if (res.get().getStatus() == -1) {
                returnMessageError("EL TRAMITE NO TIENE UN STATUS VALIDO");
                return res;
            }
        } catch (SQLException ex) {
            returnMessageError(ex.getMessage());
            log(ex, "valid");
        }
        return res;
    }
}
