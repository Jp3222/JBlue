package jsoftware.com.jblue.model.service;

import java.sql.SQLException;
import java.util.Optional;
import jsoftware.com.jblue.model.abst.AbstractService;
import jsoftware.com.jblue.model.dao.ProcessDAO;
import jsoftware.com.jblue.model.dao.ProcessWaterIntakeUserDAO;
import jsoftware.com.jblue.model.dao.SequenceDAO;
import jsoftware.com.jblue.model.dto.AddressDTO;
import jsoftware.com.jblue.model.dto.TransactionHistoryDTO;
import jsoftware.com.jblue.model.dto.UserDTO;
import jsoftware.com.jblue.model.dto.wrp.UserRegisterWrapperDTO;
import jsoftware.com.jblue.model.exp.ServiceException;
import jsoftware.com.jblue.model.exp.imp.KeyNotGenerateException;
import jsoftware.com.jblue.sys.SystemSession;
import jsoftware.com.jblue.utils.platf.FuncLogs;
import jsoftware.com.jutil.db.JDBConnection;

/**
 * Servicio de registro integral de usuarios y domicilios en JBlue.
 *
 * @author juanp
 */
public class UserRegisterService extends AbstractService {

    private static final long serialVersionUID = 1L;

    private final TransactionHistoryService transaction_service;
    private final UserService user_service;
    private final AddressService address_service;
    private final WaterIntakeUserService water_intake_user_service;
    private final WaterIntakeService water_intake_service;
    private final ProcessDAO process_dao;
    private final ProcessWaterIntakeUserDAO pro_dao;
    private final SequenceDAO sequence_dao;

    public UserRegisterService(boolean dev_flag, String process_name) {
        super(dev_flag, process_name);
        this.transaction_service = new TransactionHistoryService(dev_flag, process_name);
        this.user_service = new UserService(dev_flag, process_name);
        this.address_service = new AddressService(dev_flag, process_name);
        this.water_intake_user_service = new WaterIntakeUserService(dev_flag, process_name);
        this.water_intake_service = new WaterIntakeService(dev_flag, process_name);
        this.process_dao = new ProcessDAO(dev_flag, process_name);
        this.pro_dao = new ProcessWaterIntakeUserDAO(dev_flag, process_name);
        this.sequence_dao = new SequenceDAO(dev_flag, process_name);
    }

    public boolean save(JDBConnection connection, SystemSession ss, UserRegisterWrapperDTO dto) {
        if (dto == null || dto.getUser() == null || dto.getAddress() == null) {
            return returnMessageError("DATOS INCOMPLETOS PARA EL REGISTRO DE USUARIO");
        }

        // 1. Registro inicial de auditoría (fuera de la transacción de negocio para conservar bitácora si hay rollback)
        TransactionHistoryDTO transaction = ss.getTransactionHistoryDTO(dto.getTransaction());
        try {
            boolean txCreated = transaction_service.insert(connection, ss, transaction);
            if (!txCreated || transaction_service.isError()) {
                return returnMessageError("ERROR AL INICIAR LA TRANSACCION");
            }
        } catch (SQLException ex) {
            FuncLogs.log(getClass(), ex, process_name, "save_tx_init", ex.getMessage());
            return returnMessageError(ex.getMessage());
        } catch (ServiceException ex) {
            FuncLogs.log(getClass(), ex, process_name, "save_tx_init", ex.getMessage());
            return returnMessageError(ex.getErrorCode(), ex.getMessage());
        }

        int transaction_id = transaction.getId();
        boolean operationSuccess = false;

        try {
            // 2. Bloque transaccional principal (Usuario + Domicilio)
            connection.setAutoCommit(false);
            int final_employee = ss.getCurrentEmployee().getId();
            int final_office = ss.getCurrent_instance().getOffice_id();
            UserDTO user = dto.getUser();
            user.setLast_employee_update(final_employee);
            user.setOffice_id(final_office);
            user.setStatus(0);
            boolean userExists = user_service.exist(connection, ss, user);
            if (user_service.isError()) {
                rollback(connection);
                return returnMessageError(user_service.getErrorCode(), user_service.getUserMessage());
            }
            if (userExists) {
                Optional<UserDTO> op = user_service.exist(connection, ss, user.getId());
                if (op.isEmpty()) {
                    rollback(connection);
                    return returnMessageError("USUARIO NO ENCONTRADO POR ID");
                }
                // Verifica en tu UserService si el orden es (oldUser, newUser) o (newUser, oldUser)
                boolean updated = user_service.update(connection, ss, op.get(), user, transaction_id);
                if (!updated || user_service.isError()) {
                    rollback(connection);
                    return returnMessageError(user_service.getErrorCode(), user_service.getUserMessage());
                }
            } else {
                boolean saved = user_service.save(connection, ss, user);
                if (!saved || user_service.isError()) {
                    rollback(connection);
                    return returnMessageError(user_service.getErrorCode(), user_service.getUserMessage());
                }
            }
            AddressDTO address = dto.getAddress();
            address.setUser_id(user.getId());
            address.setEmployee_id(final_employee);
            address.setOffice_id(final_office);
            address.setStatus(1);
            boolean addressInserted = address_service.insert(connection, ss, address, transaction_id);
            if (!addressInserted || address_service.isError()) {
                rollback(connection);
                return returnMessageError(address_service.getErrorCode(), address_service.getUserMessage());
            }
            commit(connection);
            operationSuccess = true;
        } catch (KeyNotGenerateException ex) {
            System.getLogger(UserRegisterService.class.getName()).log(System.Logger.Level.ERROR, (String) null, ex);
        } finally {
            connection.setAutoCommit(true);
        }

        // 3. Cierre de bitácora de transacción (ahora sí alcanzable tras el commit)
        if (operationSuccess) {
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

        return returnMessageOk("OPERACION EXITOSA");
    }

    public boolean exists(JDBConnection connection, SystemSession ss, UserDTO dto) {
        boolean exist = user_service.exist(connection, ss, dto);
        if (user_service.isError()) {
            returnMessageError(user_service.getErrorCode(), user_service.getUserMessage());
            return false;
        }
        if (exist) {
            user_service.set(connection, dto);
        }
        return exist;
    }
}
