/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package jsoftware.com.jblue.model.service;

import java.net.UnknownHostException;
import java.sql.SQLException;
import jsoftware.com.jblue.model.constants.Const;
import jsoftware.com.jblue.model.dao.AddressDAO;
import jsoftware.com.jblue.model.dto.AddressDTO;
import jsoftware.com.jblue.model.exp.imp.CorruptInsertionException;
import jsoftware.com.jblue.model.abst.AbstractService;
import jsoftware.com.jblue.model.dto.ProgramHistoryDTO;
import jsoftware.com.jblue.model.exp.ServiceException;
import jsoftware.com.jblue.model.exp.imp.KeyNotGenerateException;
import jsoftware.com.jblue.sys.SystemSession;
import jsoftware.com.jutil.db.JDBConnection;

/**
 *
 * @author juanp
 */
public class AddressService extends AbstractService {

    private static final long serialVersionUID = 1L;

    private AddressDAO dao;
    private HistoryService hys;

    public AddressService(boolean dev_flag, String process_name) {
        super(dev_flag, process_name);
        dao = new AddressDAO(dev_flag, process_name);
        hys = new HistoryService(dev_flag, process_name);
    }

    public boolean insert(JDBConnection connection, SystemSession ss, AddressDTO dto, int transaction_id) throws KeyNotGenerateException {
        boolean res = false;
        try {
            res = dao.exists(connection, dto);
            if (res) {
                return res;
            }
            res = dao.insert(connection, dto);
            if (!res) {
                return returnMessageError("NO SE PUDO REGISTRAR LA CALLE");
            }
            ProgramHistoryDTO history = ss.getProgramHistoryDTO(transaction_id, Const.INDEX_USR_ADDRESS, dto.getId(), true);
            history.setDescription("SE REGISTRO EL DOMICILIO NO: %s".formatted(dto.getId()));
            res = hys.insert(connection, ss, history);
            if (!res) {
                return returnMessageError("REGISTRO EN BITACORA CORRUPTO");
            }
            res = true;
        } catch (SQLException e) {
            returnMessageError(e.getErrorCode(), e.getMessage());
            log(e, "insert");
        } catch (CorruptInsertionException e) {
            returnMessageError(e.getErrorCode(), e.getUserMessage());
            log(e, "insert");
        } catch (ServiceException | UnknownHostException ex) {
            System.getLogger(AddressService.class.getName()).log(System.Logger.Level.ERROR, (String) null, ex);
        }
        return res;
    }
}
