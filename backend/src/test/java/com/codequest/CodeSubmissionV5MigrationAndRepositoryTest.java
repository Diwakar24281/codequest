package com.codequest;

import com.codequest.entity.CodeSubmission;
import com.codequest.entity.ProgrammingLanguage;
import com.codequest.entity.Role;
import com.codequest.entity.SubmissionStatus;
import com.codequest.entity.User;
import com.codequest.repository.CodeSubmissionRepository;
import com.codequest.repository.UserRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class CodeSubmissionV5MigrationAndRepositoryTest {

    @Autowired private CodeSubmissionRepository codeSubmissionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clean() {
        codeSubmissionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void flywayAppliesV1ThroughV5Cleanly() {
        List<String> versions = jdbcTemplate.queryForList(
                "SELECT version FROM flyway_schema_history WHERE version IS NOT NULL AND success = TRUE ORDER BY installed_rank ASC",
                String.class);
        assertThat(versions).containsExactly("1", "2", "3", "4", "5");
    }

    @Test
    void v5BackfillsAllHistoricalRowsAsLegacyAndPreservesOriginalData() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:v5_backfill_test;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                "sa",
                ""
        );

        Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .target("4")
                .load()
                .migrate();

        JdbcTemplate isolatedJdbc = new JdbcTemplate(ds);
        isolatedJdbc.update(
                "INSERT INTO users (id, email, password_hash, full_name, role) VALUES (1, 'hist@codequest.dev', 'hash', 'Historical User', 'STUDENT')");
        isolatedJdbc.update(
                "INSERT INTO code_submissions (id, user_id, language, source_code, stdout, stderr, passed, execution_ms) " +
                        "VALUES (10, 1, 'PYTHON', 'print(42)', '42', NULL, TRUE, 12)");
        isolatedJdbc.update(
                "INSERT INTO code_submissions (id, user_id, language, source_code, stdout, stderr, passed, execution_ms) " +
                        "VALUES (11, 1, 'PYTHON', '1/0', '', 'ZeroDivisionError', FALSE, 9)");

        Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .target("5")
                .load()
                .migrate();

        List<Map<String, Object>> rows = isolatedJdbc.queryForList(
                "SELECT id, status, passed, stdout, stderr FROM code_submissions ORDER BY id ASC");

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).get("status")).isEqualTo("LEGACY");
        assertThat(rows.get(0).get("passed")).isEqualTo(true);
        assertThat(rows.get(0).get("stdout")).isEqualTo("42");
        assertThat(rows.get(0).get("stderr")).isNull();

        assertThat(rows.get(1).get("status")).isEqualTo("LEGACY");
        assertThat(rows.get(1).get("passed")).isEqualTo(false);
        assertThat(rows.get(1).get("stdout")).isEqualTo("");
        assertThat(rows.get(1).get("stderr")).isEqualTo("ZeroDivisionError");
    }

    @Test
    void savesRetrievesAndScopesSubmissionsByUserOwnership() {
        User userA = new User();
        userA.setFullName("Student A");
        userA.setEmail("studenta@codequest.dev");
        userA.setPasswordHash("hashed");
        userA.setRole(Role.STUDENT);
        userA = userRepository.save(userA);

        User userB = new User();
        userB.setFullName("Student B");
        userB.setEmail("studentb@codequest.dev");
        userB.setPasswordHash("hashed");
        userB.setRole(Role.STUDENT);
        userB = userRepository.save(userB);

        CodeSubmission subA = new CodeSubmission();
        subA.setUser(userA);
        subA.setLanguage(ProgrammingLanguage.JAVA);
        subA.setSourceCode("public class Main { public static void main(String[] a){ System.out.println(7); } }");
        subA.setStdinInput("input-1");
        subA.setExpectedOutput("7");
        subA.setStdout("7");
        subA.setStatus(SubmissionStatus.SUCCESS);
        subA.setTestResultsJson("[{\"passed\":true}]");
        subA.setPassed(true);
        subA.setExecutionMs(85);
        subA = codeSubmissionRepository.save(subA);

        CodeSubmission subB = new CodeSubmission();
        subB.setUser(userB);
        subB.setLanguage(ProgrammingLanguage.PYTHON);
        subB.setSourceCode("print('hi')");
        subB.setStatus(SubmissionStatus.RUNTIME_ERROR);
        subB.setPassed(false);
        codeSubmissionRepository.save(subB);

        List<CodeSubmission> aList = codeSubmissionRepository.findTop20ByUserIdOrderByCreatedAtDescIdDesc(userA.getId());
        assertThat(aList).hasSize(1);
        assertThat(aList.get(0).getStatus()).isEqualTo(SubmissionStatus.SUCCESS);
        assertThat(aList.get(0).getStdinInput()).isEqualTo("input-1");
        assertThat(aList.get(0).getExpectedOutput()).isEqualTo("7");
        assertThat(aList.get(0).getTestResultsJson()).isEqualTo("[{\"passed\":true}]");

        assertThat(codeSubmissionRepository.findByIdAndUserId(subA.getId(), userA.getId())).isPresent();
        assertThat(codeSubmissionRepository.findByIdAndUserId(subA.getId(), userB.getId())).isEmpty();
        assertThat(codeSubmissionRepository.findById(subA.getId())).isPresent();
    }
}
