package com.factory.erp;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

/** 管理员为工人、组长和业务岗位开通角色账号。 */
@RestController
@RequestMapping("/api/v1/users")
public class UserAdminController {
    private final JdbcTemplate db;
    private final BCryptPasswordEncoder encoder=new BCryptPasswordEncoder();
    public UserAdminController(JdbcTemplate db){this.db=db;}

    record NewUser(@NotBlank String username,@NotBlank String displayName,
                   @NotBlank @Size(min=12) String password,@NotBlank String roleCode){}

    @GetMapping
    public List<Map<String,Object>> users(){
        return db.queryForList("SELECT u.id,u.username,u.display_name displayName,u.active,GROUP_CONCAT(r.code ORDER BY r.code) roles FROM app_user u LEFT JOIN user_role ur ON ur.user_id=u.id LEFT JOIN role r ON r.id=ur.role_id GROUP BY u.id,u.username,u.display_name,u.active ORDER BY u.id DESC LIMIT 1000");
    }

    @Transactional @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> create(@Valid @RequestBody NewUser r){
        Integer roleExists=db.queryForObject("SELECT COUNT(*) FROM role WHERE code=?",Integer.class,r.roleCode());
        if(roleExists==null||roleExists!=1)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"角色不存在");
        Number id=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("app_user").usingGeneratedKeyColumns("id").usingColumns("username","display_name","password_hash","active").executeAndReturnKey(Map.of("username",r.username(),"display_name",r.displayName(),"password_hash",encoder.encode(r.password()),"active",1));
        db.update("INSERT INTO user_role(user_id,role_id) SELECT ?,id FROM role WHERE code=?",id.longValue(),r.roleCode());
        return Map.of("id",id,"username",r.username(),"displayName",r.displayName(),"role",r.roleCode(),"status","ACTIVE");
    }
    @PutMapping("/{workerId}/team/{leaderId}")
    @Transactional
    public Map<String, Long> assignTeam(@PathVariable long workerId, @PathVariable long leaderId) {
        int changed = db.update("""
            INSERT INTO work_team_member(worker_id,leader_id)
            SELECT w.id,l.id FROM app_user w JOIN app_user l ON l.id=?
            JOIN user_role ur ON ur.user_id=l.id JOIN role r ON r.id=ur.role_id AND r.code='LEADER'
            WHERE w.id=? AND w.active=1 AND l.active=1
            ON DUPLICATE KEY UPDATE leader_id=l.id
            """, leaderId, workerId);
        if (changed == 0 && db.queryForObject(
                "SELECT COUNT(*) FROM work_team_member WHERE worker_id=? AND leader_id=?",
                Integer.class, workerId, leaderId) == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "工人或组长账号无效");
        }
        return Map.of("workerId", workerId, "leaderId", leaderId);
    }
}
