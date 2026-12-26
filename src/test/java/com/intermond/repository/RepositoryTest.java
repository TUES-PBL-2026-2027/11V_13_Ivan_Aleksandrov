package com.intermond.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.intermond.TestcontainersConfiguration;
import com.intermond.domain.Company;
import com.intermond.domain.Email;
import com.intermond.domain.MailKind;
import com.intermond.domain.PendingConfirmation;
import com.intermond.domain.Route;
import com.intermond.domain.Todo;
import com.intermond.domain.TodoStatus;
import com.intermond.domain.User;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the repositories against real Postgres 16 with the Flyway schema, so constraints and JSONB are exercised. */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class RepositoryTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-18T10:00:00Z");

    @Autowired
    private TestEntityManager db;
    @Autowired
    private TodoRepository todos;
    @Autowired
    private CompanyRepository companies;
    @Autowired
    private EmailRepository emails;
    @Autowired
    private PendingConfirmationRepository pending;
    @Autowired
    private PostgreSQLContainer postgres;

    private User ivan;

    @BeforeEach
    void createUser() {
        ivan = db.persist(new User("oid-ivan", "Ivan"));
    }

    @Test
    void openTodos_areOrderedByRank_withUnrankedLast_andWithoutDoneOnes() {
        Todo unranked = db.persist(new Todo(email("m1", ivan, NOW)));
        Todo second = todo(email("m2", ivan, NOW), 2);
        Todo first = todo(email("m3", ivan, NOW), 1);
        todo(email("m4", ivan, NOW), 3).close(TodoStatus.DONE);
        todo(email("m6", ivan, NOW), 4).close(TodoStatus.DISMISSED);
        todo(email("m5", db.persist(new User("oid-other", "Other")), NOW), 1);
        db.flush();

        assertThat(todos.findOpen("oid-ivan")).containsExactly(first, second, unranked);
    }

    @Test
    void company_isFoundByNameIgnoringCase() {
        Company saved = companies.save(new Company("Trans Logistics OOD"));

        assertThat(companies.findByNameIgnoreCase("trans logistics ood")).contains(saved);
    }

    @Test
    void cyrillicCompany_isFoundIgnoringCase() {
        Company saved = companies.save(new Company("Транс Логистик ООД"));

        assertThat(companies.findByNameIgnoreCase("ТРАНС ЛОГИСТИК оод")).contains(saved);
    }

    @Test
    void company_withSameNameInOtherCase_isRejectedByUniqueIndex() {
        db.persistAndFlush(new Company("Trans Logistics OOD"));

        assertThatThrownBy(() -> db.persistAndFlush(new Company("TRANS LOGISTICS OOD")))
                .hasMessageContaining("companies_name_ci");
    }

    @Test
    void email_keepsExtractedFieldsAsJson() {
        Email mail = new Email("m1", ivan, NOW);
        mail.analysed("Invoice 42", "Please pay", "hash", MailKind.INVOICE, Map.of("company", "ACME", "amount", 120.5));
        emails.save(mail);
        db.flush();
        db.clear();

        Email loaded = emails.findById("m1").orElseThrow();

        assertThat(loaded.getKind()).isEqualTo(MailKind.INVOICE);
        assertThat(loaded.getData()).containsEntry("company", "ACME").containsEntry("amount", 120.5);
    }

    @Test
    void inbox_returnsOnlyThatUsersNewestEmails_upToTheLimit() {
        email("old", ivan, NOW.minusDays(2));
        email("new", ivan, NOW);
        email("middle", ivan, NOW.minusDays(1));
        email("someone-else", db.persist(new User("oid-other", "Other")), NOW.plusDays(1));

        assertThat(emails.findByUserEntraOidOrderByReceivedAtDesc("oid-ivan", Limit.of(2)))
                .extracting(Email::getId).containsExactly("new", "middle");
    }

    @Test
    void todo_remembersCheckedSentEmails() {
        Todo todo = todo(email("m1", ivan, NOW), 1);
        todo.markChecked(Set.of("sent-1", "sent-2"));
        db.flush();
        db.clear();

        assertThat(todos.findByIdAndEmailUserEntraOid(todo.getId(), "oid-ivan").orElseThrow().getCheckedSentIds())
                .containsExactlyInAnyOrder("sent-1", "sent-2");
    }

    @Test
    void route_withNegativeLoad_isRejectedByCheckConstraint() {
        Company company = db.persist(new Company("ACME"));

        assertThatThrownBy(() -> db.persistAndFlush(new Route(company, null, "Sofia", "Varna", new BigDecimal("-1"))))
                .hasMessageContaining("routes_load_kg_check");
    }

    @Test
    void pendingCount_countsOnlyThatUsersConfirmations() {
        pending.save(new PendingConfirmation(email("m1", ivan, NOW), Map.of("company", "ACME")));
        pending.save(new PendingConfirmation(email("m2", db.persist(new User("oid-other", "Other")), NOW), Map.of()));
        db.flush();

        assertThat(pending.countByEmailUserEntraOid("oid-ivan")).isEqualTo(1);
    }

    @Test
    void upgradeFromTheFirstSchema_keepsTodos_andAllowsDismissingThem() {
        var fresh = new DriverManagerDataSource(postgres.getJdbcUrl() + "&currentSchema=upgrade",
                postgres.getUsername(), postgres.getPassword());
        FluentConfiguration flyway = Flyway.configure().dataSource(fresh);
        JdbcTemplate sql = new JdbcTemplate(fresh);
        flyway.target("1").load().migrate();
        sql.update("insert into users (entra_oid, display_name) values ('oid', 'Ivan')");
        sql.update("insert into emails (id, user_id, subject, kind, content_hash, received_at) "
                + "select 'm1', id, 'Offer', 'load', 'hash', now() from users");
        sql.update("insert into todos (email_id) values ('m1')");

        flyway.target("latest").load().migrate();

        assertThat(sql.update("update todos set status = 'dismissed' where status = 'open'")).isEqualTo(1);
        assertThatThrownBy(() -> sql.update("update todos set status = 'lost'"))
                .hasMessageContaining("todos_status_check");
    }

    @Test
    void upgradeToRoles_makesTheFirstManagerAppManager_andTheOtherManagersClientAdmins() {
        var fresh = new DriverManagerDataSource(postgres.getJdbcUrl() + "&currentSchema=upgrade_roles",
                postgres.getUsername(), postgres.getPassword());
        FluentConfiguration flyway = Flyway.configure().dataSource(fresh);
        JdbcTemplate sql = new JdbcTemplate(fresh);
        flyway.target("5").load().migrate();
        sql.update("insert into users (entra_oid, display_name, manager) values ('oid-staff', 'Staff', false)");
        sql.update("insert into users (entra_oid, display_name, manager) values ('oid-boss', 'Boss', true)");
        sql.update("insert into users (entra_oid, display_name, manager) values ('oid-second', 'Second', true)");

        flyway.target("6").load().migrate();

        assertThat(sql.queryForList("select role from users order by id", String.class))
                .containsExactly("employee", "app_manager", "client_admin");
    }

    private Email email(String id, User user, OffsetDateTime receivedAt) {
        Email mail = new Email(id, user, receivedAt);
        mail.analysed("Subject " + id, "", "hash-" + id, MailKind.LOAD, Map.of());
        return db.persist(mail);
    }

    private Todo todo(Email mail, int rank) {
        Todo todo = new Todo(mail);
        todo.rank(rank, "reason");
        return db.persist(todo);
    }
}
