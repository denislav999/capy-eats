package capyeats.order.scheduling;

import capyeats.order.service.OrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Slf4j
@Component
public class StaleOrderCancellationJob {
    private final OrderService orderService;

    public StaleOrderCancellationJob(OrderService orderService) {
        this.orderService = orderService;
    }

    @Scheduled(cron = "${orders.stale-cancellation.cron:0 0 3 * * *}", zone = "Europe/Sofia")
    public void cancelStaleOrders() {
        Instant cutoff = Instant.now().minus(24, ChronoUnit.HOURS);
        int canceledOrders = orderService.cancelStaleOrders(cutoff);
        log.info("Canceled {} new orders placed before {}", canceledOrders, cutoff);
    }
}
