package com.tailorcards.api.orders;

import com.tailorcards.api.ledger.Channel;
import com.tailorcards.api.ledger.EntrySource;
import com.tailorcards.api.ledger.ItemKind;
import com.tailorcards.api.ledger.LedgerLot;
import com.tailorcards.api.ledger.LedgerLotRepository;
import com.tailorcards.api.ledger.LedgerSaleRepository;
import com.tailorcards.api.ledger.LedgerService;
import com.tailorcards.api.ledger.PaymentMethod;
import com.tailorcards.api.ledger.dto.SaleRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Adds website sales to the ledger. A sale needs the purchase it came from to know its cost, so it is only recorded
 * when exactly one purchase with stock left matches the card and kind; anything else is left for the owner. Runs
 * after the order is saved, in its own transaction: a ledger problem can never lose a paid order.
 */
@Component
public class OrderLedgerRecorder {

    /** One sold product. unitPrice is what the buyer paid, null when unknown. */
    public record SoldItem(Long productId, String cardRef, ItemKind kind, int quantity, BigDecimal unitPrice) {
    }

    private static final Logger log = LoggerFactory.getLogger(OrderLedgerRecorder.class);
    private static final ZoneId STORE_ZONE = ZoneId.of("America/Toronto");

    private final LedgerService ledger;
    private final LedgerLotRepository lots;
    private final LedgerSaleRepository sales;
    private final TransactionTemplate newTransaction;

    public OrderLedgerRecorder(LedgerService ledger, LedgerLotRepository lots, LedgerSaleRepository sales,
                               PlatformTransactionManager transactions) {
        this.ledger = ledger;
        this.lots = lots;
        this.sales = sales;
        this.newTransaction = new TransactionTemplate(transactions);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void recordAfterCommit(Long orderId, List<SoldItem> items) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            record(orderId, items);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                record(orderId, items);
            }
        });
    }

    void record(Long orderId, List<SoldItem> items) {
        for (SoldItem item : items) {
            try {
                newTransaction.executeWithoutResult(tx -> recordOne(orderId, item));
            } catch (RuntimeException e) {
                log.error("Order #{}: product #{} was not added to the ledger: {}", orderId, item.productId(), e.getMessage());
            }
        }
    }

    private void recordOne(Long orderId, SoldItem item) {
        if (item.quantity() <= 0 || item.unitPrice() == null || item.cardRef() == null || item.cardRef().isBlank()) {
            log.info("Order #{}: product #{} has no card id or price, so it isn't in the ledger", orderId, item.productId());
            return;
        }
        List<LedgerLot> matches = lots.findByCardRefAndKind(item.cardRef(), item.kind()).stream()
                .filter(lot -> lot.getQuantity() - sales.unitsSold(lot.getId()) >= item.quantity()).toList();
        if (matches.size() != 1) {
            log.info("Order #{}: {} purchases match product #{}, so it isn't in the ledger", orderId, matches.size(), item.productId());
            return;
        }
        ledger.recordSale(matches.getFirst().getId(), new SaleRequest(LocalDate.now(STORE_ZONE), item.quantity(),
                item.unitPrice(), Channel.WEBSITE, PaymentMethod.CARD, "Website order #" + orderId,
                clientRefPrefix(orderId) + item.productId()), EntrySource.WEBSITE);
    }

    static String clientRefPrefix(Long orderId) {
        return "web-" + orderId + "-";
    }
}
