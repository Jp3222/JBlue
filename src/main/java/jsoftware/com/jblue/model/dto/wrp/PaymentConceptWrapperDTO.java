/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package jsoftware.com.jblue.model.dto.wrp;

import java.util.Map;
import jsoftware.com.jpaymentlib.model.dto.PaymentConceptDTO;
import jsoftware.com.jpaymentlib.model.dto.PaymentImportDTO;

/**
 *
 * @author juanp
 */
public final class PaymentConceptWrapperDTO extends ModuleWrapperDTO {

    private static final long serialVersionUID = 1L;
    private PaymentConceptDTO concept;
    private PaymentImportDTO imports;

    public PaymentConceptWrapperDTO() {
        super("8", "CONCEPTO DE PAGO", 4, "REGISTRO DE CONCEPTO POR MODULO DEL SISTEMA");
        this.clear();
    }

    @Override
    public void clear() {
        this.concept = new PaymentConceptDTO();
        this.imports = new PaymentImportDTO();
    }

    public PaymentConceptDTO getConcept() {
        return concept;
    }

    public void setConcept(PaymentConceptDTO concept) {
        this.concept = concept;
    }

    public PaymentImportDTO getImports() {
        return imports;
    }

    public void setImports(PaymentImportDTO imports) {
        this.imports = imports;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("PaymentConceptWrapperDTO{");
        sb.append("concept=").append(concept);
        sb.append(", imports=").append(imports);
        sb.append('}');
        return sb.toString();
    }

}
