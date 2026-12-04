package com.elec5619.tripplanner;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A spike: can the real schema, with its foreign keys, be loaded for tests?
 *
 * Every other test in this package runs on a schema Hibernate generates from
 * the entities, and no entity maps an association, so none of
 * schema-v2.sql's twenty references exist while they run. Nothing can
 * observe a cascade. This slice loads the file itself instead.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:schema_v2;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=file:../docs/database/schema-v2.sql",
})
class SchemaConstraintsIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    /**
     * That the file parses at all is the thing worth asserting first: it is
     * written for PostgreSQL, and if H2 ever stops accepting some of it the
     * two tests below would otherwise fail for a reason that looks like a
     * schema bug.
     */
    @Test
    void theRealSchemaLoadsWithItsForeignKeys() {
        assertThat(count("TABLES WHERE TABLE_SCHEMA = 'PUBLIC'"))
                .as("tables created from schema-v2.sql").isEqualTo(12);
        assertThat(count("TABLE_CONSTRAINTS WHERE CONSTRAINT_TYPE = 'FOREIGN KEY'"))
                .as("foreign keys, none of which exist in the generated schema").isEqualTo(20);
        assertThat(count("TABLE_CONSTRAINTS WHERE CONSTRAINT_TYPE = 'CHECK'"))
                .as("check constraints").isGreaterThan(0);
    }

    private Integer count(String from) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA." + from,
                Integer.class);
    }

    @Test
    void deletingATripCascadesToWhatHangsOffIt() {
        jdbc.update("INSERT INTO users (id, email, password_hash, display_name)"
                + " VALUES (1, 'a@example.com', 'x', 'Alice')");
        jdbc.update("INSERT INTO trips (id, created_by, name, destination, start_date,"
                + " end_date, group_size) VALUES (1, 1, 'Kyoto', 'Kyoto', DATE '2027-04-01',"
                + " DATE '2027-04-08', 2)");
        jdbc.update("INSERT INTO trip_members (trip_id, user_id, personal_budget)"
                + " VALUES (1, 1, 100.00)");

        jdbc.update("DELETE FROM trips WHERE id = 1");

        // Invisible to every other test in this package, because the schema
        // they run against has no foreign keys at all.
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM trip_members WHERE trip_id = 1", Integer.class))
                .isZero();
    }

    @Test
    void deletingAnActivityLeavesTheExpenseAndNullsTheLink() {
        jdbc.update("INSERT INTO users (id, email, password_hash, display_name)"
                + " VALUES (2, 'b@example.com', 'x', 'Bob')");
        jdbc.update("INSERT INTO trips (id, created_by, name, destination, start_date,"
                + " end_date, group_size) VALUES (2, 2, 'Kyoto', 'Kyoto', DATE '2027-04-01',"
                + " DATE '2027-04-08', 2)");
        jdbc.update("INSERT INTO activities (id, trip_id, created_by, name, activity_type,"
                + " location_name, activity_date) VALUES (1, 2, 2, 'Tea ceremony',"
                + " 'ATTRACTION', 'Gion', DATE '2027-04-02')");
        jdbc.update("INSERT INTO expenses (id, trip_id, activity_id, paid_by, description,"
                + " amount, category) VALUES (1, 2, 1, 2, 'Tickets', 75.00, 'Activities')");

        jdbc.update("DELETE FROM activities WHERE id = 1");

        // The behaviour the cross-module test had to leave unasserted: the
        // expense outlives the activity, and the link becomes null rather
        // than dangling.
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM expenses WHERE id = 1", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT activity_id FROM expenses WHERE id = 1", Integer.class)).isNull();
    }
}
