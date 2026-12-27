package com.tailorcards.api;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("V18: back photos and card ids on existing listings")
class BackPhotosMigrationTest {

    private final DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:mem:v18_" + UUID.randomUUID()
            + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1", "sa", "");
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    @Test
    @DisplayName("Adds each back after the front, skips replaced photos, and only fills in missing ids")
    void addsBacksAndIds() {
        migrateTo("17");
        product(12, "Elite Trainer Box", null, "Prismatic Evolutions", "/images/12-front.jpg", null);
        product(29, "Charizard GX", "SM60", "SM Black Star Promo", "https://assets.tcgdex.net/en/sm/smp/SM60/high.webp", null);
        photo(29, 0, "/images/29-front.jpg");
        product(42, "Dragonite EX", "271/217", "Ascended Heroes", "https://example.com/new.jpg", null);
        photo(42, 0, "/images/other.jpg");
        product(25, "Emma", "107", "Chaos Rising", "/images/25-front.jpg", "kept-1");

        migrateTo("18");

        assertThat(photos(12)).containsExactly("0:/images/12-back.jpg");
        assertThat(photos(29)).containsExactly("0:/images/29-front.jpg", "1:/images/29-back.jpg");
        assertThat(photos(42)).containsExactly("0:/images/other.jpg");
        assertThat(cardId(29)).isEqualTo("smp-SM60");
        assertThat(cardId(42)).isEqualTo("me02.5-271");
        assertThat(cardId(25)).isEqualTo("kept-1");
        assertThat(cardId(12)).isNull();
    }

    private void migrateTo(String version) {
        Flyway.configure().dataSource(dataSource).target(version)
                .initSql(H2PostgresSequenceFunctions.CREATE_PG_GET_SERIAL_SEQUENCE + ";" + H2PostgresSequenceFunctions.CREATE_SETVAL)
                .load().migrate();
    }

    private void product(long id, String name, String number, String set, String image, String cardId) {
        jdbc.update("INSERT INTO products (id, name, price, stock, category_id, card_number, card_set, image_url, pokemontcg_id) "
                + "VALUES (?, ?, 10, 1, (SELECT MIN(id) FROM categories), ?, ?, ?, ?)", id, name, number, set, image, cardId);
    }

    private void photo(long id, int position, String url) {
        jdbc.update("INSERT INTO product_photos (product_id, position, url) VALUES (?, ?, ?)", id, position, url);
    }

    private List<String> photos(long id) {
        return jdbc.queryForList("SELECT position || ':' || url FROM product_photos WHERE product_id = ? ORDER BY position", String.class, id);
    }

    private String cardId(long id) {
        return jdbc.queryForObject("SELECT pokemontcg_id FROM products WHERE id = ?", String.class, id);
    }
}
