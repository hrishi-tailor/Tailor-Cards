package com.tailorcards.api.orders;

import com.tailorcards.api.entity.Order;
import com.tailorcards.api.ledger.Channel;
import com.tailorcards.api.ledger.EntrySource;
import com.tailorcards.api.ledger.ItemKind;
import com.tailorcards.api.ledger.LedgerSale;
import com.tailorcards.api.ledger.LedgerSaleRepository;
import com.tailorcards.api.ledger.LedgerService;
import com.tailorcards.api.ledger.dto.LotRequest;
import com.tailorcards.api.repository.OrderRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("Admin orders")
class AdminOrderIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private OrderRepository orders;
    @Autowired private OrderLedgerRecorder recorder;
    @Autowired private LedgerService ledger;
    @Autowired private LedgerSaleRepository sales;

    @Test
    @DisplayName("Orders are admin-only")
    void adminOnly() throws Exception {
        mvc.perform(get("/api/admin/orders")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/admin/orders/1/shipped").contentType(MediaType.APPLICATION_JSON).content("{\"shipped\":true}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Newest first with items and address; shipped can be set and undone")
    void listAndShip() throws Exception {
        Order order = order();
        mvc.perform(get("/api/admin/orders").with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(order.getId()))
                .andExpect(jsonPath("$[0].items[0]").value("1 x Mewtwo (#16)"))
                .andExpect(jsonPath("$[0].shippingAddress").value("Test Buyer\n1 Main St"));
        ship(order, true).andExpect(jsonPath("$.shippedAt").isNotEmpty());
        ship(order, false).andExpect(jsonPath("$.shippedAt").isEmpty());
    }

    @Test
    @DisplayName("A sale goes to the ledger once when exactly one purchase matches the card and kind")
    void recordsMatchingPurchase() {
        String card = "test-" + UUID.randomUUID();
        lot(card, ItemKind.SINGLE);
        lot(card, ItemKind.GRADED);
        Order order = order();
        var item = new OrderLedgerRecorder.SoldItem(16L, card, ItemKind.SINGLE, 1, new BigDecimal("60.00"));

        recorder.record(order.getId(), List.of(item));
        recorder.record(order.getId(), List.of(item));

        assertThat(sales.countByClientRefStartingWith(OrderLedgerRecorder.clientRefPrefix(order.getId()))).isEqualTo(1);
        LedgerSale sale = sales.findByClientRef("web-" + order.getId() + "-16").orElseThrow();
        assertThat(sale.getChannel()).isEqualTo(Channel.WEBSITE);
        assertThat(sale.getSource()).isEqualTo(EntrySource.WEBSITE);
        assertThat(sale.getUnitPriceCad()).isEqualByComparingTo("60.00");
    }

    @Test
    @DisplayName("Two possible purchases, or none: nothing is guessed")
    void skipsAmbiguousPurchases() {
        String card = "test-" + UUID.randomUUID();
        lot(card, ItemKind.SINGLE);
        lot(card, ItemKind.SINGLE);
        Order order = order();
        recorder.record(order.getId(), List.of(
                new OrderLedgerRecorder.SoldItem(16L, card, ItemKind.SINGLE, 1, new BigDecimal("60.00")),
                new OrderLedgerRecorder.SoldItem(17L, "unknown-card", ItemKind.SINGLE, 1, new BigDecimal("60.00"))));
        assertThat(sales.countByClientRefStartingWith(OrderLedgerRecorder.clientRefPrefix(order.getId()))).isZero();
    }

    private org.springframework.test.web.servlet.ResultActions ship(Order order, boolean shipped) throws Exception {
        return mvc.perform(put("/api/admin/orders/" + order.getId() + "/shipped").with(admin())
                .contentType(MediaType.APPLICATION_JSON).content("{\"shipped\":" + shipped + "}")).andExpect(status().isOk());
    }

    private Order order() {
        return orders.save(Order.builder().stripeSessionId("cs_" + UUID.randomUUID()).status("PAID").currency("CAD")
                .amountTotal(new BigDecimal("60.00")).items("1 x Mewtwo (#16)").shippingAddress("Test Buyer\n1 Main St").build());
    }

    private void lot(String card, ItemKind kind) {
        ledger.createLot(new LotRequest("Test card", kind, card, 1, new BigDecimal("40.00"), LocalDate.of(2026, 1, 1),
                Channel.CARD_SHOW, null, null, null, null), EntrySource.MANUAL);
    }

    private static RequestPostProcessor admin() {
        return httpBasic("admin", "test-admin-password");
    }
}
