package com.factory.erp;

import jakarta.servlet.http.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;
import java.util.*;

@Configuration
public class AccessControl implements WebMvcConfigurer {
    private final JdbcTemplate db;
    AccessControl(JdbcTemplate db){this.db=db;}
    @Override public void addInterceptors(InterceptorRegistry registry){registry.addInterceptor(new HandlerInterceptor(){
        @Override public boolean preHandle(HttpServletRequest req,HttpServletResponse res,Object handler)throws Exception{
            String path=req.getRequestURI();if(path.startsWith("/api/v1/auth/"))return true;
            String h=req.getHeader("Authorization");if(h==null||!h.startsWith("Bearer ")){res.sendError(401,"Bearer token required");return false;}
            String hash=AuthController.sha(h.substring(7));var rows=db.queryForList("SELECT u.id,u.username FROM app_session s JOIN app_user u ON u.id=s.user_id WHERE s.token_hash=? AND s.expires_at>NOW() AND u.active=1",hash);
            if(rows.size()!=1){res.sendError(401,"Session expired");return false;}long uid=((Number)rows.get(0).get("id")).longValue();
            if ((path.equals("/api/v1/users") || path.startsWith("/api/v1/users/")) && db.queryForObject("SELECT COUNT(*) FROM user_role ur JOIN role r ON r.id=ur.role_id WHERE ur.user_id=? AND r.code='ADMIN'",Integer.class,uid)==0){res.sendError(403,"Administrator required");return false;} String permission=permissionFor(req.getMethod(),path);if(permission!=null){Integer allowed=db.queryForObject("SELECT COUNT(*) FROM user_role ur JOIN role_permission rp ON rp.role_id=ur.role_id JOIN permission p ON p.id=rp.permission_id WHERE ur.user_id=? AND p.code=?",Integer.class,uid,permission);if(allowed==null||allowed==0){res.sendError(403,"Permission denied");return false;}}
            req.setAttribute("erp.userId",uid);return true;
        }
        @Override public void afterCompletion(HttpServletRequest req,HttpServletResponse res,Object handler,Exception ex){Object uid=req.getAttribute("erp.userId");if(uid instanceof Long id&&req.getMethod().matches("POST|PUT|PATCH|DELETE")&&res.getStatus()<400){try{db.update("INSERT INTO audit_log(user_id,action,entity_type,after_json) VALUES(?,?,?,JSON_OBJECT('path',?,'status',?))",id,req.getMethod(),req.getRequestURI().split("/").length>3?req.getRequestURI().split("/")[3]:"API",req.getRequestURI(),res.getStatus());}catch(Exception ignored){/* audit failure should be visible in DB health monitoring */}}}
    }).addPathPatterns("/api/v1/**").excludePathPatterns("/api/v1/auth/**");}
    private String permissionFor(String method,String path){if(path.startsWith("/api/v1/inventory/extra-material-requests/") && path.endsWith("/review"))return "order.write";if(method.equals("GET") && path.equals("/api/v1/inventory/extra-material-requests"))return "order.read";if(method.equals("GET") && path.startsWith("/api/v1/reports/") && path.endsWith(".xlsx"))return "finance.read";if(path.equals("/api/v1/users")||path.startsWith("/api/v1/users/"))return "system.admin";if(method.equals("POST") && path.startsWith("/api/v1/finance/entries/"))return "finance.write";if(path.equals("/api/v1/dashboard/summary"))return "finance.read";if(path.contains("reports")&&(path.contains("approve")||path.contains("reject")||path.contains("pending")))return "report.review";if(path.contains("inventory")||path.contains("shipments")||path.contains("materials")||path.contains("suppliers"))return "inventory.write";if(path.contains("quality")||path.contains("wip"))return "report.review";if(path.contains("bom")||path.contains("skus"))return "bom.write";if(path.contains("reports"))return "report.submit";if(method.equals("GET"))return path.contains("finance")||path.contains("payroll")?"finance.read":"order.read";return "order.write";}
}
