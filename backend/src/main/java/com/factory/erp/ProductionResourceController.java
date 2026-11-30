package com.factory.erp;

import java.time.LocalDate;
import java.util.List;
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
@RequestMapping("/api/v1/production-resources")
public class ProductionResourceController {
    private final JdbcTemplate db;
    public ProductionResourceController(JdbcTemplate db) { this.db=db; }

    record Resource(@Pattern(regexp="TEAM|MACHINE") @NotNull String type,
                    @NotBlank @Size(max=48) String code,
                    @NotBlank @Size(max=96) String name, @Min(1) int dailyCapacity) {}
    record Booking(@NotNull Long teamId,@NotNull Long machineId,@NotNull LocalDate start,
                   @NotNull LocalDate end,@Min(0) @Max(127) int priority) {}

    @GetMapping
    public Object list() {
        return db.queryForList("SELECT id,resource_type type,code,name,daily_capacity dailyCapacity FROM production_resource ORDER BY resource_type,code");
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Object create(@Valid @RequestBody Resource input) {
        var id=new SimpleJdbcInsert(db).withTableName("production_resource").usingGeneratedKeyColumns("id")
            .usingColumns("resource_type","code","name","daily_capacity")
            .executeAndReturnKey(Map.of("resource_type",input.type(),"code",input.code(),
                "name",input.name(),"daily_capacity",input.dailyCapacity()));
        return Map.of("id",id);
    }

    @PutMapping("/bookings/{orderId}")
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Object book(@PathVariable long orderId,@Valid @RequestBody Booking input,
                       @RequestAttribute("erp.userId") long actor) {
        long days=java.time.temporal.ChronoUnit.DAYS.between(input.start(),input.end())+1;
        if(days<1 || days>90 || input.teamId().equals(input.machineId()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"排产天数或资源无效");
        var order=db.queryForList("SELECT status FROM production_order WHERE id=? FOR UPDATE",orderId);
        if(order.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"工单不存在");
        if(!"PLANNED".equals(order.get(0).get("status")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"工单状态不允许调整排产");
        // 固定资源锁顺序，防止两个工单同时占用同一产能。
        var resources=db.queryForList("""
            SELECT id,resource_type,daily_capacity FROM production_resource
            WHERE id IN (?,?) ORDER BY id FOR UPDATE
            """,input.teamId(),input.machineId());
        if(resources.size()!=2 || resources.stream().noneMatch(r ->
            "TEAM".equals(r.get("resource_type")) && input.teamId().equals(((Number)r.get("id")).longValue()))
            || resources.stream().noneMatch(r ->
            "MACHINE".equals(r.get("resource_type")) && input.machineId().equals(((Number)r.get("id")).longValue())))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"请选择有效班组和机台");
        long pieces=db.queryForObject("SELECT COALESCE(SUM(planned_qty),0) FROM production_order_line WHERE production_order_id=?",Long.class,orderId);
        if(pieces<1 || pieces>Integer.MAX_VALUE)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"工单计划量无效");
        db.update("DELETE FROM production_resource_booking WHERE production_order_id=?",orderId);
        long remaining=pieces;
        for(LocalDate date=input.start();!date.isAfter(input.end()) && remaining>0;date=date.plusDays(1)) {
            long capacity=remaining;
            for(var resource:resources) {
                long used=db.queryForObject("SELECT COALESCE(SUM(quantity),0) FROM production_resource_booking WHERE resource_id=? AND work_date=?",
                    Long.class,resource.get("id"),date);
                capacity=Math.min(capacity,((Number)resource.get("daily_capacity")).longValue()-used);
            }
            if(capacity<=0) continue;
            for(var resource:resources) db.update("INSERT INTO production_resource_booking(production_order_id,resource_id,work_date,quantity) VALUES(?,?,?,?)",
                orderId,resource.get("id"),date,capacity);
            remaining-=capacity;
        }
        if(remaining>0) throw new ResponseStatusException(HttpStatus.CONFLICT,"日期范围内班组或机台剩余产能不足");
        db.update("UPDATE production_order SET planned_start=?,planned_end=?,priority=? WHERE id=?",input.start(),input.end(),input.priority(),orderId);
        db.update("INSERT INTO audit_log(user_id,action,entity_type,entity_id,after_json) VALUES(?,'BOOK_RESOURCES','PRODUCTION_ORDER',?,JSON_OBJECT('teamId',?,'machineId',?))",
            actor,orderId,input.teamId(),input.machineId());
        return Map.of("id",orderId,"scheduledQty",pieces);
    }

    @GetMapping("/bookings/{orderId}")
    public List<Map<String,Object>> bookings(@PathVariable long orderId) {
        return db.queryForList("""
            SELECT r.id resourceId,r.resource_type type,r.name,b.work_date workDate,b.quantity
            FROM production_resource_booking b JOIN production_resource r ON r.id=b.resource_id
            WHERE b.production_order_id=? ORDER BY b.work_date,r.resource_type
            """,orderId);
    }
}
