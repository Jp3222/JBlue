/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package jsoftware.com.jblue.model.service;

import java.io.Serializable;
import java.net.UnknownHostException;
import java.sql.SQLException;
import java.util.Optional;
import jsoftware.com.jblue.model.abst.AbstractService;
import jsoftware.com.jblue.model.constants.Const;
import jsoftware.com.jblue.model.dao.BlockedUserDAO;
import jsoftware.com.jblue.model.dao.BlockedValuesDAO;
import jsoftware.com.jblue.model.dao.UserDao;
import jsoftware.com.jblue.model.dto.BlockedUserDTO;
import jsoftware.com.jblue.model.dto.BlockedValuesDTO;
import jsoftware.com.jblue.model.dto.ProgramHistoryDTO;
import jsoftware.com.jblue.model.dto.UserDTO;
import jsoftware.com.jblue.model.exp.ServiceException;
import jsoftware.com.jblue.model.exp.imp.CorruptInsertionException;
import jsoftware.com.jblue.model.exp.imp.CorruptUpdateException;
import jsoftware.com.jblue.model.exp.imp.KeyNotGenerateException;
import jsoftware.com.jblue.model.factories.DTOsDefaultFactory;
import jsoftware.com.jblue.sys.SystemSession;
import jsoftware.com.jblue.utils.platf.FuncLogs;
import jsoftware.com.jutil.db.JDBConnection;

/**
 *
 * @author juanp
 */
public class UserService extends AbstractService implements Serializable {

    private static final long serialVersionUID = 1L;

    private final UserDao user_dao;
    private final BlockedUserDAO blocked_dao;
    private final BlockedValuesDAO value_bloq_dao;
    private final HistoryService history_dao;

    public UserService(boolean flag_dev, String name_module) {
        super(flag_dev, name_module);
        user_dao = new UserDao(flag_dev, name_module);
        blocked_dao = new BlockedUserDAO(flag_dev, name_module);
        value_bloq_dao = new BlockedValuesDAO(flag_dev, name_module);
        history_dao = new HistoryService(flag_dev, name_module);
    }

    public boolean save(JDBConnection connection, SystemSession ss, UserDTO dto) {
        return save(connection, ss, dto, -1);
    }

    /**
     * METODO QUE REGISTRA UN USUARIO SIGUIENDO EL SIGUIENTE FLUJO
     * <br> 1.- SE REVISA SI ALGUN VALOR QUE LLEVE DEL DTO DEL USUARIO ESTA
     * BLOQUEADO
     * <br>1.1 SI ES ASI, SE ARROJA UN ERROR CON EL DATO BLOQUEADO, FECHA, FOLIO
     * Y MOTIVO
     * <br>1.2 SI NO ES ASI, SE REGISTRA EL USUARIO
     * <br>2 SI NO ES ASI, SE REGISTRA EL MOVIMIENTO EN EL HISTORIAL DEL
     * PROGRAMA
     *
     * @param connection - conexion activa
     * @param ss - Sesion del sistema
     * @param dto - DTO del usuario
     * @param transaction_id - id de la transaccion para el movimiento historico
     * @return true si la funcion se ejecuto correctamente
     */
    public boolean save(JDBConnection connection, SystemSession ss, UserDTO dto, int transaction_id) {
        boolean res = false;
        int user_id = -1;
        try {
            Optional<BlockedValuesDTO> opt = value_bloq_dao.exists(connection, dto);
            res = opt.isEmpty();
            if (res) {
                BlockedValuesDTO g = opt.get();
                String msg = "EL SIGUIENTE VALOR: %s FUE BLOQUEADO EN LA FECHA %s CON FOLIO: %s POR EL SIGUIENTE MOTIVO: ";
                returnMessageError(Integer.parseInt(g.getId()), msg.formatted(
                        g.getLockValue(),
                        g.getDateRegister(),
                        g.getObservationLock()
                ));
                return !res;
            }
            //SE REGISTRA EL USUARIO
            user_id = user_dao.insert(connection, dto);
            res = user_id > 0;
            if (!res) {
                returnMessageError("REGISTRO DE USUARIO CORRUPTO");
            }
            //SE REGISTRA EL MOVIMIENTO EN EL HISTORIAL
            ProgramHistoryDTO history = ss.getProgramHistoryDTO(transaction_id, Const.INDEX_USR_USER, user_id, true);
            history.setDescription("SE ACTUALIZO EL USUARIO: %s - %s".formatted(
                    dto.getId(), dto.toString()
            ));
            res = history_dao.insert(connection, ss, history);
            if (!res) {
                returnMessageError("REGISTRO EN BITACORA CORRUPTO");
            }
            commit(connection);
            return returnMessageOk("OPERACION EXITOSA");
        } catch (CorruptInsertionException | KeyNotGenerateException ex) {
            rollback(connection);
            returnMessageError(ex.getErrorCode(), ex.getUserMessage());
            FuncLogs.log(getClass(), ex, process_name, "save", ex.getMessage());
        } catch (SQLException | ServiceException | UnknownHostException ex) {
            rollback(connection);
            returnMessageError("ERROR AL REGISTRAR EL USUARIO");
            FuncLogs.log(getClass(), ex, process_name, "save", ex.getMessage());
        }
        return res;
    }

    /**
     *
     * @param connection
     * @param ss
     * @param user_old
     * @param user_new
     * @param transaction_id
     * @return
     */
    public boolean update(JDBConnection connection, SystemSession ss, UserDTO user_old, UserDTO user_new, int transaction_id) {
        boolean res = false;
        try {
            Optional<BlockedValuesDTO> opt = value_bloq_dao.exists(connection, user_old);
            res = opt.isEmpty();
            if (res) {
                BlockedValuesDTO g = opt.get();
                String msg = "EL SIGUIENTE VALOR: %s FUE BLOQUEADO EN LA FECHA %s CON FOLIO: %s POR EL SIGUIENTE MOTIVO: ";
                returnMessageError(Integer.parseInt(g.getId()), msg.formatted(
                        g.getLockValue(),
                        g.getDateRegister(),
                        g.getObservationLock()
                ));
                return !res;
            }
            // SE VERIFICAN LOS DATOS QUE SE PUEDEN ACTUALIZAR
            res = updateRfc(user_old, user_new) && user_dao.updateRfc(connection, user_new);
            if (!res) {
                return returnMessageError("NO SE PUDO ACTUALIZAR EL RFC DEL USUARIO");
            }

            res = updateCurp(user_old, user_new) && user_dao.updateCurp(connection, user_new);
            if (!res) {
                return returnMessageError("NO SE PUDO ACTUALIZAR LA CURP DEL USUARIO");
            }

            res = updateBirthday(user_old, user_new) && user_dao.updateBirthdate(connection, user_new);
            if (!res) {
                return returnMessageError("NO SE PUDO ACTUALIZAR LA FECHA DE NACIMIENTO");
            }

            res = updateName(user_old, user_new) && user_dao.updateName(connection, user_new);
            if (!res) {
                return returnMessageError("NO SE PUDO ACTUALIZAR EL NOMBRE DE USUARIO");
            }

            res = updateInfoContact(user_old, user_new) && user_dao.updateInfoContact(connection, user_new);
            if (!res) {
                return returnMessageError("NO SE PUDO ACTUALIZAR LA INFORMACION DE CONTACTO");
            }

            res = updateUserType(user_old, user_new) && user_dao.updateUserType(connection, user_new);
            if (!res) {
                return returnMessageError("NO SE PUDO ACTUALIZAR EL TIPO DE USUARIO");
            }

            //SE REGISTRA EL MOVIMIENTO EN EL HISTORIAL
            ProgramHistoryDTO history = ss.getProgramHistoryDTO(transaction_id, Const.INDEX_USR_USER, user_new.getId(), true);
            history.setDescription("SE ACTUALIZO EL USUARIO: %s - %s".formatted(
                    user_new.getId(), user_new.toString()
            ));
            res = history_dao.insert(connection, ss, history);
            if (!res) {
                returnMessageError("REGISTRO EN BITACORA CORRUPTO");
            }
            commit(connection);
            return returnMessageOk("OPERACION EXITOSA");
        } catch (CorruptInsertionException | KeyNotGenerateException ex) {
            rollback(connection);
            returnMessageError(ex.getErrorCode(), ex.getUserMessage());
            FuncLogs.log(getClass(), ex, process_name, "save", ex.getMessage());
        } catch (SQLException | ServiceException | UnknownHostException ex) {
            rollback(connection);
            returnMessageError("ERROR AL REGISTRAR EL USUARIO");
            FuncLogs.log(getClass(), ex, process_name, "save", ex.getMessage());
        } catch (CorruptUpdateException ex) {
            System.getLogger(UserService.class.getName()).log(System.Logger.Level.ERROR, (String) null, ex);
        }
        return res;
    }

    /**
     * Metodo que verifica la existencia de un usuario y su status actual
     *
     * @param connection
     * @param ss
     * @param user
     * @return
     */
    public boolean exist(JDBConnection connection, SystemSession ss, UserDTO user) {
        boolean res = false;
        try {
            // Delegamos la búsqueda al DAO y enriquecemos el DTO
            res = user_dao.exists(connection, user);

            if (!res) {
                return res; // Si no existe en DB, salimos con false
            }

            // CORRECCIÓN: Validación de ID (Recuperado del Map del DTO)
            int id_raw = user.getId();
            boolean id_err = id_raw == -1;

            if (id_err) {
                returnMessageError(1, "EL ID RECUPERADO NO ES VALIDO");
                return true; // Forzamos false por inconsistencia de datos
            }

            // CORRECCIÓN: Ahora validamos la llave "status" (no "id" repetido)
            int status_raw = user.getStatus();
            boolean status_err = status_raw == -1;

            if (status_err) {
                returnMessageError(2, "EL STATUS RECUPERADO NO ES VALIDO");
                return true;
            }

            // Lógica de Negocio: Validación de estados específicos
            // Usamos el método getStatus() que realiza el cast final según tu estándar
            int currentStatus = user.getStatus();

            /**
             * [1] SI EL USUARIO TIENE INFORMACION EXISTENTE EN OTRA OFICINA,
             * VERIFICAR SI EXISTE UN BLOQUEO AUTORIZADO
             * <br>
             * [2]SI NO EXISTE UN BLOQUEO AUTORIZADO, ESTE SE GENERARA
             * AUTORMATICAMENTE
             */
            int office_raw = user.getOffice_id();
            boolean office_id = office_raw == -1;
            if (currentStatus == Const.INDEX_STATUS_ACTIVO_1 && office_id && user.getOffice_id() != ss.getCurrent_instance().getOffice_id()) {
                //VERIFICAR SI EL BLOQUEO AUTORIZADO EXISTE
                Optional<BlockedUserDTO> bloq = blocked_dao.existLockAut(connection, user.getId());
                //SI NO ES ASI, GENERARLO
                if (bloq.isEmpty()) {
                    BlockedUserDTO dto = DTOsDefaultFactory
                            .getInstance()
                            .getProcessLockDTO(
                                    user.getLast_employee_update(),
                                    user.getOffice_id()
                            );
                    dto.put("user_id", user.getId());
                    blocked_dao.insert(connection, dto);
                    returnMessageError(7, "LA INFORMACION DEL USUARIO EXISTE EN OTRA OFICINA, DEBERA REVISAR LA INFORMACION Y SI ES CONSISTENTE QUITAR EL BLOQUEO");
                    return true;
                }
            }

            /**
             * NO SE PUEDE REGISTRAR UN USUARIO SI YA ESTA REGISTRADO, EN ESTE
             * CASO DAR DE ALTA UNA NUEVA TOMA, NO UN NUEVO TITULAR
             */
            if (currentStatus == Const.INDEX_STATUS_ACTIVO_1) {
                returnMessageError(7, "LA INFORMACION DEL USUARIO YA EXISTE, POR LO QUE NO SE PUEDE REGISTRAR COMO NUEVO TITULAR");
                return true;
            }

            /**
             * SI FUE DESHABILITADO REVISAR PORQUE Y SI EL MOTIVO NO ES
             * PROBLEMA, PUEDE HABILITARLO NUEVAMNETE
             */
            if (currentStatus == Const.INDEX_STATUS_INACTIVO_2) {
                returnMessageError(4, "ESTE USUARIO FUE DESHABILITADO, REVISAR LOS MODULOS DE AUDITORIA CORRESPONDIENTES A ESTE EVENTO");
                return true;
            }
            /**
             * SI FUE ELIMINADO Y REQUIERE VOLVER A HABILITARSE SE DEBERA TRATAR
             * EL CASO CON UN ADMINISTRADOR O ALGUIEN CON USUARIO ROOT
             */
            if (currentStatus == Const.INDEX_STATUS_ELIMINADO_3) {
                returnMessageError(3, "ESTE USUARIO FUE ELIMINADO, POR LO QUE LA INFORMACION DEBERA TRATARSE CON SU ADMINISTRADOR CORRESPONDIENTE");
                return true;
            }

            /**
             * SI FUE PUESTO EN SITUACION CRITICA REVISAR PORQUE Y SI EL BLOQUEO
             * NO ES PROBLEMA PARA UNA NUEVA TOMA, QUITARLO
             */
            if (currentStatus == Const.INDEX_STATUS_SITUACION_CRITICA_31) {
                returnMessageError(5, "ESTE USUARIO SE ENCUENTRA EN SITUACION CRITICA, REVISAR LOS MODULOS DE AUDITORIA CORRESPONDIENTES A ESTE EVENTO");
                return true;
            }

            /**
             * SI FUE REPORTADO REVISAR PORQUE Y SI EL BLOQUEO NO ES PROBLEMA
             * PARA UNA NUEVA TOMA, QUITARLO
             */
            if (currentStatus == Const.INDEX_STATUS_REPORTADO_32) {
                returnMessageError(6, "ESTE USUARIO SE ENCUENTRA REPORTADO, REVISAR LOS MODULOS DE AUDITORIA CORRESPONDIENTES A ESTE EVENTO");
                return true;
            }

        } catch (SQLException ex) {
            returnMessageError(ex.getMessage());
            log(ex, "exist");
        } catch (CorruptInsertionException | KeyNotGenerateException ex) {
            returnMessageError(ex.getErrorCode(), ex.getUserMessage());
            log(ex, "exist");
        }
        return res;
    }

    /**
     * Metodo que verifica la existencia de un usuario y su status actual
     *
     * @param connection
     * @param ss
     * @param id
     * @return
     */
    public Optional<UserDTO> exist(JDBConnection connection, SystemSession ss, int id) {
        try {
            // Delegamos la búsqueda al DAO y enriquecemos el DTO
            Optional<UserDTO> existsById = user_dao.existsById(connection, id);
            return existsById;
        } catch (SQLException ex) {
            System.getLogger(UserService.class.getName()).log(System.Logger.Level.ERROR, (String) null, ex);
        }
        return Optional.empty();
    }

    /**
     * METODO QUE ASIGNA DATOS EXISTENTES
     *
     * @param connection - conexion activa
     * @param user - dto del usuario
     */
    public void set(JDBConnection connection, UserDTO user) {
        try {
            boolean set = user_dao.set(connection, user);
            if (!set) {
                returnMessageError(1, "LOS DATOS NO PUDIERON SER ASIGNADOS");
            }
        } catch (SQLException ex) {
            returnMessageError(ex.getMessage());
            log(ex, "exist");
        }
    }

    private boolean updateRfc(UserDTO user_old, UserDTO user_new) {
        return !user_old.getRfc().equalsIgnoreCase(user_new.getRfc());
    }

    private boolean updateCurp(UserDTO user_old, UserDTO user_new) {
        return !user_old.getCurp().equalsIgnoreCase(user_new.getCurp());
    }

    private boolean updateBirthday(UserDTO user_old, UserDTO user_new) {
        return !user_old.getBirthdate().equals(user_new.getBirthdate());
    }

    private boolean updateUserType(UserDTO user_old, UserDTO user_new) {
        return user_old.getUser_type() != user_new.getUser_type();
    }

    private boolean updateName(UserDTO user_old, UserDTO user_new) {
        return !user_old.getFirst_name().equalsIgnoreCase(user_new.getFirst_name())
                || !user_old.getLast_name1().equalsIgnoreCase(user_new.getLast_name1())
                || !user_old.getLast_name2().equalsIgnoreCase(user_new.getLast_name2());
    }

    private boolean updateInfoContact(UserDTO user_old, UserDTO user_new) {
        return !user_old.getEmail().equalsIgnoreCase(user_new.getEmail())
                || !user_old.getPhone_number1().equalsIgnoreCase(user_new.getPhone_number1())
                || !user_old.getPhone_number2().equalsIgnoreCase(user_new.getPhone_number2());
    }

}
