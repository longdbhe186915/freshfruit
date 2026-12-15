package com.group6.freshfruit.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@Tag("db")
class DemoAccountsTest {
    @Autowired DemoAccounts demo;
    @Autowired JdbcClient jdbc;
    @Autowired PasswordEncoder encoder;

    @Test
    void taiKhoanMoiDungVaiTroVaKhongTaoTrung() {
        demo.run(null);
        demo.run(null);
        for (var account : List.of(
                List.of("0900000006", "farmowner@freshfruit.test", "farm_owner"),
                List.of("0900000007", "fieldstaff@freshfruit.test", "field_staff"))) {
            var user = jdbc.sql("SELECT id, password_hash FROM users WHERE phone = ? AND email = ?")
                    .params(account.get(0), account.get(1)).query().singleRow();
            assertTrue(encoder.matches("FreshFruit@123", (String) user.get("password_hash")));
            assertEquals(List.of(account.get(2)), jdbc.sql("""
                    SELECT r.code FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                    WHERE ur.user_id = ? ORDER BY r.code
                    """).param(user.get("id")).query(String.class).list());
        }
    }
}
