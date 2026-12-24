package com.paycore.admin;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {
    private final JdbcTemplate jdbc;
    public AdminController(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @GetMapping("/users")
    public List<Map<String,Object>> users(@RequestParam(defaultValue="50") int limit, @RequestParam(defaultValue="0") int offset) {
        return jdbc.queryForList("select id,email,role,status,created_at from app_users order by created_at desc limit ? offset ?", Math.max(1,Math.min(limit,100)), Math.max(0,offset));
    }
    @GetMapping("/transfers")
    public List<Map<String,Object>> transfers(@RequestParam(defaultValue="50") int limit, @RequestParam(defaultValue="0") int offset) {
        return jdbc.queryForList("select id,source_wallet_id,destination_wallet_id,amount,currency,status,created_at from transfers order by created_at desc limit ? offset ?", Math.max(1,Math.min(limit,100)), Math.max(0,offset));
    }
    @GetMapping("/audit-logs")
    public List<Map<String,Object>> auditLogs(@RequestParam(defaultValue="50") int limit, @RequestParam(defaultValue="0") int offset) {
        return jdbc.queryForList("select id,actor_user_id,action,entity_type,entity_id,outcome,correlation_id,created_at from audit_logs order by created_at desc limit ? offset ?", Math.max(1,Math.min(limit,100)), Math.max(0,offset));
    }
}
