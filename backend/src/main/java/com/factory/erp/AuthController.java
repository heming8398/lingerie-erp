package com.factory.erp;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

@RestController @RequestMapping("/api/v1/auth")
public class AuthController {
    private final JdbcTemplate db; private final BCryptPasswordEncoder encoder=new BCryptPasswordEncoder(); private final SecureRandom random=new SecureRandom();
    @Value("${ERP_BOOTSTRAP_SECRET:}") private String bootstrapSecret;
    AuthController(JdbcTemplate db){this.db=db;}
    record Bootstrap(@NotBlank String secret,@NotBlank String username,@NotBlank String displayName,@NotBlank String password){}
    record Login(@NotBlank String username,@NotBlank String password){}
    @PostMapping("/bootstrap") public Map<String,Object> bootstrap(@Valid @RequestBody Bootstrap r){
        Integer users=db.queryForObject("SELECT COUNT(*) FROM app_user",Integer.class);if(users!=null&&users>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"系统管理员已初始化");
        if(bootstrapSecret.isBlank()||!MessageDigest.isEqual(bootstrapSecret.getBytes(StandardCharsets.UTF_8),r.secret().getBytes(StandardCharsets.UTF_8)))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"初始化密钥不正确");
        if(r.password().length()<12)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"管理员密码至少12位");
        Number uid=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("app_user").usingGeneratedKeyColumns("id").usingColumns("username","display_name","password_hash","active").executeAndReturnKey(Map.of("username",r.username(),"display_name",r.displayName(),"password_hash",encoder.encode(r.password()),"active",1));
        db.update("INSERT INTO user_role(user_id,role_id) SELECT ?,id FROM role WHERE code='ADMIN'",uid.longValue());db.update("INSERT IGNORE INTO role_permission(role_id,permission_id) SELECT r.id,p.id FROM role r CROSS JOIN permission p WHERE r.code='ADMIN'");
        return Map.of("userId",uid,"username",r.username(),"status","BOOTSTRAPPED");
    }
    @PostMapping("/login") public Map<String,Object> login(@Valid @RequestBody Login r){
        var users=db.queryForList("SELECT id,display_name,password_hash FROM app_user WHERE username=? AND active=1",r.username());if(users.size()!=1||!encoder.matches(r.password(),String.valueOf(users.get(0).get("password_hash"))))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"用户名或密码错误");
        byte[] bytes=new byte[32];random.nextBytes(bytes);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);String hash=sha(token);long uid=((Number)users.get(0).get("id")).longValue();db.update("DELETE FROM app_session WHERE expires_at<NOW()");db.update("INSERT INTO app_session(token_hash,user_id,expires_at) VALUES(?,?,?)",hash,uid,LocalDateTime.now().plusHours(8));
        return Map.of("token",token,"expiresIn",28800,"userId",uid,"displayName",String.valueOf(users.get(0).get("display_name")));
    }
    @PostMapping("/logout") public Map<String,Object> logout(@RequestHeader(value="Authorization",required=false) String auth){if(auth!=null&&auth.startsWith("Bearer "))db.update("DELETE FROM app_session WHERE token_hash=?",sha(auth.substring(7)));return Map.of("status","SIGNED_OUT");}
    static String sha(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
}
