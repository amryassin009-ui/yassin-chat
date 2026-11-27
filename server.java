package com.yassin.yassinchat;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.web.servlet.server.ServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.config.annotation.*;

import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpSession;

import java.util.*;
import java.util.regex.Pattern;

@SpringBootApplication
@RestController
public class server implements WebMvcConfigurer {

    private final JdbcTemplate db;
    private final BCryptPasswordEncoder encoder =
            new BCryptPasswordEncoder();

    public server(JdbcTemplate db) {
        this.db = db;
    }

    public static void main(String[] args) {
        SpringApplication.run(server.class, args);
        System.out.println("YassinChat Server Started!");
    }

    @PostConstruct
    public void createTables() {

        db.execute("""
            CREATE TABLE IF NOT EXISTS users (
                id BIGSERIAL PRIMARY KEY,
                username VARCHAR(30) UNIQUE NOT NULL,
                name VARCHAR(60) NOT NULL,
                password_hash VARCHAR(100) NOT NULL,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """);

        db.execute("""
            CREATE TABLE IF NOT EXISTS messages (
                id BIGSERIAL PRIMARY KEY,
                sender VARCHAR(30) NOT NULL,
                receiver VARCHAR(30) NOT NULL,
                content TEXT NOT NULL,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """);
    }

    @Override
    public void addResourceHandlers(
            ResourceHandlerRegistry registry) {

        registry.addResourceHandler("/style.css")
                .addResourceLocations("classpath:/");

        registry.addResourceHandler("/script.js")
                .addResourceLocations("classpath:/");
    }

    @GetMapping("/")
    public org.springframework.core.io.Resource home() {
        return new org.springframework.core.io.ClassPathResource(
                "index.html"
        );
    }

    @GetMapping("/api/status")
    public Map<String, Object> status() {
        return Map.of(
                "success", true,
                "message", "YassinChat is online"
        );
    }

    @PostMapping("/api/register")
    public ResponseEntity<?> register(
            @RequestBody Map<String, String> data) {

        String name = data.getOrDefault("name", "").trim();
        String username = data.getOrDefault("username", "")
                .trim().toLowerCase();
        String password = data.getOrDefault("password", "");

        if (name.isEmpty() || name.length() > 60) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "الاسم غير صالح"));
        }

        if (!Pattern.matches("[a-z0-9_]{3,30}", username)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error",
                            "اسم المستخدم يجب أن يكون 3 إلى 30 حرفاً أو رقماً"));
        }

        if (password.length() < 8 || password.length() > 72) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error",
                            "كلمة المرور يجب أن تكون 8 أحرف على الأقل"));
        }

        try {
            db.update(
                    """
                    INSERT INTO users
                    (username, name, password_hash)
                    VALUES (?, ?, ?)
                    """,
                    username,
                    name,
                    encoder.encode(password)
            );

            return ResponseEntity.ok(
                    Map.of("success", true,
                           "message", "تم إنشاء الحساب")
            );

        } catch (org.springframework.dao.DuplicateKeyException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error",
                            "اسم المستخدم مستخدم بالفعل"));
        }
    }

    @PostMapping("/api/login")
    public ResponseEntity<?> login(
            @RequestBody Map<String, String> data,
            HttpSession session) {

        String username = data.getOrDefault("username", "")
                .trim().toLowerCase();

        String password = data.getOrDefault("password", "");

        List<Map<String, Object>> users = db.queryForList(
                "SELECT * FROM users WHERE username = ?",
                username
        );

        if (users.isEmpty()) {
            return ResponseEntity.status(401)
                    .body(Map.of("error", "بيانات الدخول غير صحيحة"));
        }

        Map<String, Object> user = users.get(0);

        String hash = (String) user.get("password_hash");

        if (!encoder.matches(password, hash)) {
            return ResponseEntity.status(401)
                    .body(Map.of("error", "بيانات الدخول غير صحيحة"));
        }

        session.setAttribute("username", username);

        return ResponseEntity.ok(
                Map.of(
                        "success", true,
                        "username", username,
                        "name", user.get("name")
                )
        );
    }

    @GetMapping("/api/me")
    public ResponseEntity<?> me(HttpSession session) {

        String username = (String) session.getAttribute("username");

        if (username == null) {
            return ResponseEntity.status(401)
                    .body(Map.of("error", "سجل الدخول أولاً"));
        }

        return ResponseEntity.ok(
                db.queryForMap(
                        "SELECT username, name FROM users WHERE username = ?",
                        username
                )
        );
    }

    @PostMapping("/api/logout")
    public Map<String, Object> logout(HttpSession session) {
        session.invalidate();
        return Map.of("success", true);
    }

    @GetMapping("/api/users")
    public ResponseEntity<?> searchUsers(
            @RequestParam(defaultValue = "") String search,
            HttpSession session) {

        String me = (String) session.getAttribute("username");

        if (me == null) {
            return ResponseEntity.status(401)
                    .body(Map.of("error", "سجل الدخول أولاً"));
        }

        List<Map<String, Object>> results = db.queryForList(
                """
                SELECT username, name
                FROM users
                WHERE username LIKE ?
                AND username <> ?
                ORDER BY username
                LIMIT 30
                """,
                "%" + search.trim().toLowerCase() + "%",
                me
        );

        return ResponseEntity.ok(results);
    }

    @PostMapping("/api/messages")
    public ResponseEntity<?> sendMessage(
            @RequestBody Map<String, String> data,
            HttpSession session) {

        String sender = (String) session.getAttribute("username");

        if (sender == null) {
            return ResponseEntity.status(401)
                    .body(Map.of("error", "سجل الدخول أولاً"));
        }

        String receiver = data.getOrDefault("receiver", "")
                .trim().toLowerCase();

        String content = data.getOrDefault("content", "");

        if (receiver.isEmpty()
                || content.isBlank()
                || content.length() > 5000
                || receiver.equals(sender)) {

            return ResponseEntity.badRequest()
                    .body(Map.of("error", "بيانات الرسالة غير صحيحة"));
        }

        Integer count = db.queryForObject(
                "SELECT COUNT(*) FROM users WHERE username = ?",
                Integer.class,
                receiver
        );

        if (count == null || count == 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "المستخدم غير موجود"));
        }

        db.update(
                """
                INSERT INTO messages (sender, receiver, content)
                VALUES (?, ?, ?)
                """,
                sender,
                receiver,
                content
        );

        return ResponseEntity.ok(Map.of("success", true));
    }

    @GetMapping("/api/messages")
    public ResponseEntity<?> getMessages(
            @RequestParam String with,
            HttpSession session) {

        String me = (String) session.getAttribute("username");

        if (me == null) {
            return ResponseEntity.status(401)
                    .body(Map.of("error", "سجل الدخول أولاً"));
        }

        String other = with.trim().toLowerCase();

        List<Map<String, Object>> messages = db.queryForList(
                """
                SELECT id, sender, receiver, content, created_at
                FROM messages
                WHERE (sender = ? AND receiver = ?)
                   OR (sender = ? AND receiver = ?)
                ORDER BY id
                LIMIT 500
                """,
                me, other, other, me
        );

        return ResponseEntity.ok(messages);
    }
}