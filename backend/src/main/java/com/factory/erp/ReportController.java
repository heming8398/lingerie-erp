package com.factory.erp;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {
    private final JdbcTemplate db;
    public ReportController(JdbcTemplate db) { this.db = db; }

    public record Submit(Long productionOrderId, Long productionLineId, Long operationId,
                         Long workerId, @Min(0) int goodQty, @Min(0) int defectQty,
                         @Min(0) int reworkQty) {}

    /** 报工先进入待审；只有审核通过后才记入WIP和计件工资的有效统计。 */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Object submit(@Valid @RequestBody Submit r, @RequestAttribute("erp.userId") long actorId) {
        if (r.productionOrderId()==null || r.productionLineId()==null || r.operationId()==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"工单、明细和工序均为必填");
        if (r.goodQty() + r.defectQty() == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "报工数量必须大于零");
        db.queryForMap("SELECT id FROM production_order_line WHERE id=? AND production_order_id=? FOR UPDATE", r.productionLineId(), r.productionOrderId());
        // 工序报工不直接叠加订单累计；同一件产品会经过多道工序，累计须按工序分别校验。
        Long prior = db.queryForObject("SELECT COALESCE(SUM(good_qty+defect_qty),0) FROM work_report WHERE production_line_id=? AND operation_id=? AND status<>'REJECTED'", Long.class, r.productionLineId(), r.operationId());
        int accepted = r.goodQty() + r.defectQty();
        int planned = db.queryForObject("SELECT planned_qty FROM production_order_line WHERE id=?", Integer.class, r.productionLineId());
        if (prior + accepted > planned) throw new ResponseStatusException(HttpStatus.CONFLICT, "该工序累计报工超过计划数量");
        Integer routeVersion = db.queryForObject("SELECT MAX(route.version_no) FROM operation_route route JOIN style_sku sku ON sku.style_id=route.style_id JOIN production_order_line pl ON pl.sku_id=sku.id WHERE pl.id=?", Integer.class, r.productionLineId());
        java.util.Map<String,Object> op;
        if (routeVersion != null) {
            var routeOps=db.queryForList("SELECT route.piece_rate FROM operation_route route JOIN style_sku sku ON sku.style_id=route.style_id JOIN production_order_line pl ON pl.sku_id=sku.id WHERE pl.id=? AND route.version_no=? AND route.operation_id=?",r.productionLineId(),routeVersion,r.operationId());
            if(routeOps.size()!=1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"报工工序不属于该款当前工艺路线");
            op=routeOps.get(0);
        } else {
            op = db.queryForMap("SELECT piece_rate FROM operation WHERE id=? AND active=1", r.operationId());
        }
        java.math.BigDecimal rate = (java.math.BigDecimal) op.get("piece_rate");
        java.math.BigDecimal wage = rate.multiply(java.math.BigDecimal.valueOf(r.goodQty())); // 返工不计工资
        db.update("INSERT INTO work_report(report_no,production_order_id,production_line_id,operation_id,worker_id,good_qty,defect_qty,rework_qty,status,piece_rate,wage_amount) VALUES(UUID(),?,?,?,?,?,?,?,'PENDING',?,?)",
                r.productionOrderId(), r.productionLineId(), r.operationId(), actorId, r.goodQty(), r.defectQty(), r.reworkQty(), rate, wage);
        return java.util.Map.of("accepted", accepted, "pieceRate", rate, "estimatedWage", wage, "status", "PENDING");
    }

    private static final String REVIEW_SCOPE = """
         AND (EXISTS (SELECT 1 FROM user_role ur JOIN role r ON r.id=ur.role_id
                     WHERE ur.user_id=? AND r.code='ADMIN')
              OR EXISTS (SELECT 1 FROM work_team_member m
                         WHERE m.worker_id=work_report.worker_id AND m.leader_id=?))
        """;
    @PostMapping("/{id}/approve")
    @Transactional
    public Object approve(@PathVariable long id,@RequestAttribute("erp.userId") long reviewer){

        var reports=db.queryForList("SELECT production_order_id,production_line_id,operation_id,good_qty,defect_qty FROM work_report WHERE id=? AND status='PENDING'" + REVIEW_SCOPE + " FOR UPDATE",id,reviewer,reviewer);
        if(reports.size()!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"报工不存在或已处理");var report=reports.get(0);
        int n=db.update("UPDATE work_report SET status='APPROVED' WHERE id=? AND status='PENDING'",id);
        if(n!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"报工不存在或已处理");
        Integer routeVersion=db.queryForObject("SELECT MAX(route.version_no) FROM operation_route route JOIN style_sku sku ON sku.style_id=route.style_id JOIN production_order_line pl ON pl.sku_id=sku.id WHERE pl.id=?",Integer.class,report.get("production_line_id"));
        Long previousOperationId;
        if(routeVersion!=null) previousOperationId=db.query("SELECT prev.operation_id FROM operation_route curr JOIN style_sku sku ON sku.style_id=curr.style_id JOIN production_order_line pl ON pl.sku_id=sku.id JOIN operation_route prev ON prev.style_id=curr.style_id AND prev.version_no=curr.version_no AND prev.sequence_no=(SELECT MAX(p.sequence_no) FROM operation_route p WHERE p.style_id=curr.style_id AND p.version_no=curr.version_no AND p.sequence_no<curr.sequence_no) WHERE pl.id=? AND curr.version_no=? AND curr.operation_id=?",rs->rs.next()?rs.getLong(1):null,report.get("production_line_id"),routeVersion,report.get("operation_id"));
        else previousOperationId=db.query("SELECT prev.id FROM operation curr JOIN operation prev ON prev.sequence_no=(SELECT MAX(p.sequence_no) FROM operation p WHERE p.active=1 AND p.sequence_no<curr.sequence_no) WHERE curr.id=? AND curr.active=1",rs->rs.next()?rs.getLong(1):null,report.get("operation_id"));
        int accepted=((Number)report.get("good_qty")).intValue()+((Number)report.get("defect_qty")).intValue();
        if(previousOperationId!=null){
            int adjusted=db.update("UPDATE wip_balance SET good_qty=good_qty-?+?,defect_qty=defect_qty+? WHERE production_line_id=? AND operation_id=? AND good_qty>=?",accepted,report.get("good_qty"),report.get("defect_qty"),report.get("production_line_id"),report.get("operation_id"),accepted);
            if(adjusted!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"当前工序收到的良品WIP不足，不能审核该报工");
        }else{
            db.update("INSERT INTO wip_balance(production_line_id,operation_id,good_qty,defect_qty) VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE good_qty=good_qty+VALUES(good_qty),defect_qty=defect_qty+VALUES(defect_qty)",report.get("production_line_id"),report.get("operation_id"),report.get("good_qty"),report.get("defect_qty"));
        }
        Long finalOperationId;
        if(routeVersion!=null) finalOperationId=db.queryForObject("SELECT route.operation_id FROM operation_route route JOIN style_sku sku ON sku.style_id=route.style_id JOIN production_order_line pl ON pl.sku_id=sku.id WHERE pl.id=? AND route.version_no=? ORDER BY route.sequence_no DESC LIMIT 1",Long.class,report.get("production_line_id"),routeVersion);
        else finalOperationId=db.queryForObject("SELECT id FROM operation WHERE active=1 ORDER BY sequence_no DESC LIMIT 1",Long.class);
        if(finalOperationId!=null&&finalOperationId==((Number)report.get("operation_id")).longValue()){int qty=((Number)report.get("good_qty")).intValue()+((Number)report.get("defect_qty")).intValue();int lineUpdated=db.update("UPDATE production_order_line SET good_qty=good_qty+?,defect_qty=defect_qty+? WHERE id=? AND good_qty+defect_qty+?<=planned_qty",report.get("good_qty"),report.get("defect_qty"),report.get("production_line_id"),qty);if(lineUpdated!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"末工序累计良品/不良超过生产计划");}
        db.update("INSERT INTO audit_log(user_id,action,entity_type,entity_id,after_json) VALUES(?,'APPROVE','WORK_REPORT',?,JSON_OBJECT('status','APPROVED'))",reviewer,id);
        return java.util.Map.of("id",id,"status","APPROVED");
    }

    @PostMapping("/{id}/reject") @Transactional
    public Object reject(@PathVariable long id,@RequestBody java.util.Map<String,Object> body, @RequestAttribute("erp.userId") long reviewer){
        String reason=String.valueOf(body.getOrDefault("reason","未填写原因"));
        int changed=db.update("UPDATE work_report SET status='REJECTED' WHERE id=? AND status='PENDING'" + REVIEW_SCOPE,id,reviewer,reviewer);if(changed!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"报工不存在或已处理");
        db.update("INSERT INTO audit_log(user_id,action,entity_type,entity_id,after_json) VALUES(?,'REJECT','WORK_REPORT',?,JSON_OBJECT('reason',?))",reviewer,id,reason);
        return java.util.Map.of("id",id,"status","REJECTED","reason",reason);
    }

    @GetMapping("/pending")
    public Object pending(@RequestAttribute("erp.userId") long reviewer){return db.queryForList("SELECT id,report_no reportNo,production_order_id productionOrderId,production_line_id productionLineId,operation_id operationId,worker_id workerId,good_qty goodQty,defect_qty defectQty,wage_amount wageAmount,reported_at reportedAt FROM work_report WHERE status='PENDING'" + REVIEW_SCOPE + " ORDER BY reported_at",reviewer,reviewer);}

    /** 工人只能读取当前登录账号的计件汇总，不接受客户端传入工人ID。 */
    @GetMapping("/me/summary")
    public Object mySummary(jakarta.servlet.http.HttpServletRequest request){
        Object user=request.getAttribute("erp.userId");if(!(user instanceof Long workerId))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"登录状态无效");
        var summary=db.queryForMap("SELECT COALESCE(SUM(CASE WHEN reported_at>=CURDATE() THEN good_qty ELSE 0 END),0) todayGoodQty,COALESCE(SUM(CASE WHEN reported_at>=CURDATE() THEN defect_qty ELSE 0 END),0) todayDefectQty,COALESCE(SUM(CASE WHEN reported_at>=CURDATE() THEN wage_amount ELSE 0 END),0) todayWage,COALESCE(SUM(good_qty),0) monthGoodQty,COALESCE(SUM(defect_qty),0) monthDefectQty,COALESCE(SUM(wage_amount),0) monthWage,COUNT(*) monthReports FROM work_report WHERE worker_id=? AND status='APPROVED' AND reported_at>=DATE_FORMAT(CURDATE(),'%Y-%m-01')",workerId);
        return Map.of("workerId",workerId,"summary",summary);
    }
}
