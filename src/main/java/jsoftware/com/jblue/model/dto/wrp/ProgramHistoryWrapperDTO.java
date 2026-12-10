/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package jsoftware.com.jblue.model.dto.wrp;

/**
 *
 * @author juanp
 */
public class ProgramHistoryWrapperDTO extends ModuleWrapperDTO {

    private static final long serialVersionUID = 1L;

    //PARAMETROS INICIALES PARA LA CONSULTA
    private int total_count;
    private int index_start;
    private int index_end;
    private int range;
    private boolean reload;
    // PARAMETROS DE BUSQUEDA
    private String employee_name;
    //

    public ProgramHistoryWrapperDTO(String module_id, String module_name) {
        super(module_id, module_name);
        this.clear();
    }

    public int getTotal_count() {
        return total_count;
    }

    public void setTotal_count(int total_count) {
        this.total_count = total_count;
    }

    public int getIndex_start() {
        return index_start;
    }

    public void setIndex_start(int index_start) {
        this.index_start = index_start;
    }

    public int getIndex_end() {
        return index_end;
    }

    public void setIndex_end(int index_end) {
        this.index_end = index_end;
    }

    public int getRange() {
        return range;
    }

    public void setRange(int range) {
        this.range = range;
    }

    public boolean isReload() {
        return reload;
    }

    public void setReload(boolean reload) {
        this.reload = reload;
    }

    public String getEmployee_name() {
        return employee_name;
    }

    public void setEmployee_name(String employee_name) {
        this.employee_name = employee_name;
    }

    @Override
    public void clear() {
        total_count = -1;
        index_start = -1;
        index_end = -1;
        range = -1;
        reload = false;
        employee_name = null;
    }

}
