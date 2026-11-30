package com.factory.erp;

import java.math.BigDecimal;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/inventory/extra-material-requests")
public class ExtraMaterialController {
    private final JdbcTemplate db;

    public ExtraMaterialController(JdbcTemplate db) { this.db=db; }

    record Request(@NotNull Long productionOrderId, @NotNull Long materialId,
                   @NotNull @DecimalMin("0.001") @Digits(integer=11,fraction=3) BigDecimal quantity,
                   @NotBlank @Size(max=500) String reason) {}
    record Review(@NotNull Boolean approved) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> create(@Valid @RequestBody Request input,
                                      @RequestAttribute("erp.userId") long actor) {
        Number id=new SimpleJdbcInsert(db).withTableName("extra_material_request").usingGeneratedKeyColumns("id")
            .usingColumns("production_order_id","material_id","quantity","reason","requested_by")
            .executeAndReturnKey(Map.of("production_order_id",input.productionOrderId(),"material_id",input.materialId(),
                "quantity",input.quantity(),"reason",input.reason(),"requested_by",actor));
        return Map.of("id",id,"status","PENDING");
    }

    @GetMapping
    public Object list() {
        return db.queryForList("""
            SELECT x.id,p.order_no orderNo,m.name material,x.quantity,x.reason,x.status,
                   x.requested_by requestedBy,x.reviewed_by reviewedBy
            FROM extra_material_request x JOIN production_order p ON p.id=x.production_order_id
            JOIN material m ON m.id=x.material_id ORDER BY x.id DESC LIMIT 500
            """);
    }

    @PostMapping("/{id}/review")
    @Transactional
    public Map<String,Object> review(@PathVariable long id,@Valid @RequestBody Review input,
                                     @RequestAttribute("erp.userId") long actor) {
        String status=input.approved()?"APPROVED":"REJECTED";
        int updated=db.update("""
            UPDATE extra_material_request SET status=?,reviewed_by=?,reviewed_at=NOW()
            WHERE id=? AND status='PENDING' AND requested_by<>?
            """,status,actor,id,actor);
        if(updated!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"申请不可审核或不能审核本人申请");
        return Map.of("id",id,"status",status);
    }
}
