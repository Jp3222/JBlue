/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package jsoftware.com.jblue.model.service;

import java.net.UnknownHostException;
import java.sql.SQLException;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import jsoftware.com.jblue.model.abst.AbstractService;
import jsoftware.com.jblue.model.constants.Const;
import jsoftware.com.jblue.model.dao.ProgramHistoryDAO;
import jsoftware.com.jblue.model.dto.ProgramHistoryDTO;
import jsoftware.com.jblue.model.dto.wrp.ProgramHistoryWrapperDTO;
import jsoftware.com.jblue.model.exp.ServiceException;
import jsoftware.com.jblue.model.exp.SystemException;
import jsoftware.com.jblue.model.exp.imp.CorruptInsertionException;
import jsoftware.com.jblue.model.exp.imp.KeyNotGenerateException;
import jsoftware.com.jblue.sys.SystemSession;
import jsoftware.com.jblue.utils.Func;
import jsoftware.com.jblue.utils.platf.FuncLogs;
import jsoftware.com.jutil.db.JDBConnection;

/**
 *
 * @author juanp
 */
public class ProgramHistoryService extends AbstractService {

    private static final long serialVersionUID = 1L;

    private ProgramHistoryDAO dao;
    private SystemSessionService system_session;
    private HistoryService history;

    public ProgramHistoryService(boolean dev_flag, String process_name) {
        super(dev_flag, process_name);
        this.dao = new ProgramHistoryDAO(dev_flag, process_name);
        this.system_session = new SystemSessionService(dev_flag, process_name);
        this.history = new HistoryService(dev_flag, process_name);
    }

    public boolean build(JDBConnection connection, SystemSession ss, ProgramHistoryWrapperDTO dto, JTable table) {
        boolean res = false;
        try {
            //VALIDACIONES DEL SISTEMA
            system_session.valid(connection, ss);
            //TOTAL DE REGISTROS EN LA TABLA
            int count = dao.getCount(connection);
            dto.setTotal_count(count);
            if (count == 0) {
                //SI ES CERO SE CORTA PARA EVITAR MOVIMIENTOS INNECESARIOS
                return returnMessageError("SIN DATOS REGISTRADOS");
            }
            //TOTAL DE REGISTROS DE LA BUSQUEDA
            int searchCount = dao.getSearchCount(connection, dto.getIndex_start(), dto.getIndex_end());
            if (searchCount == 0) {
                //SI ES CERO SE CORTA PARA EVITAR MOVIMIENTOS INNECESARIOS
                return returnMessageError("SIN DATOS REGISTRADOS");
            }
            //REGISTRO EN BITACORA
            ProgramHistoryDTO programHistoryDTO = ss.getProgramHistoryDTO(Const.INDEX_HYS_PROGRAM_HISTORY, 0, true);
            programHistoryDTO.setDescription("EL EMPLEADO: " + ss.getCurrentEmployee().getDescription() + " CONSULTO EL HISTORIAL DEL SISTEMA");
            boolean select = history.select(connection, ss, programHistoryDTO);
            if (!select) {
                return returnMessageError("NO SE PUDO REALIZAR EL REGISTRO EN BITACORA");
            }
            //CONTRUCCION DEL MODELO
            DefaultTableModel model = dao.getModel(connection, dto.getIndex_start(), dto.getIndex_end());
            if (Func.isNotNull(model)) {
                table.setModel(model);
                res = true;
            }
        } catch (SQLException | ServiceException | UnknownHostException | CorruptInsertionException | KeyNotGenerateException ex) {
            FuncLogs.log(getClass(), ex, process_name, "build", ex.getMessage());
            res = returnMessageError(ex.getMessage());
        } catch (SystemException ex) {
            FuncLogs.log(getClass(), ex, process_name, "build", ex.getMessage());
            res = returnMessageError(ex.getErrorCode(), ex.getMessage());
        }
        return res;
    }

}
