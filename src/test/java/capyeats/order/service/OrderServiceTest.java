package capyeats.order.service;

import capyeats.kitchen.model.Kitchen;
import capyeats.order.model.Order;
import capyeats.order.model.OrderStatus;
import capyeats.order.model.PaymentMethod;
import capyeats.order.model.PaymentStatus;
import capyeats.order.repository.OrderRepository;
import capyeats.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {
    @Mock private OrderRepository orders;

    private final UUID ownerId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(orders);
    }

    @ParameterizedTest
    @CsvSource({
            "CREATED, PREPARING, CASH_ON_DELIVERY, PENDING",
            "CREATED, CANCELED, CASH_ON_DELIVERY, PENDING",
            "PREPARING, DELIVERED, CASH_ON_DELIVERY, PAID",
            "PREPARING, DELIVERED, CARD, PENDING"
    })
    void appliesOnlyTheExpectedPaymentChange(OrderStatus previous, OrderStatus next, PaymentMethod method,
                                            PaymentStatus expectedPayment) {
        Order order = order(previous, method);

        service.changeOrderStatus(ownerId, orderId, next);

        assertThat(order.getOrderStatus()).isEqualTo(next);
        assertThat(order.getPaymentStatus()).isEqualTo(expectedPayment);
    }

    @ParameterizedTest
    @CsvSource({
            "CREATED, DELIVERED",
            "PREPARING, CANCELED",
            "CANCELED, PREPARING",
            "DELIVERED, PREPARING"
    })
    void rejectsInvalidTransitionsWithoutChangingOrderOrPayment(OrderStatus previous, OrderStatus next) {
        Order order = order(previous, PaymentMethod.CASH_ON_DELIVERY);

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> service.changeOrderStatus(ownerId, orderId, next));

        assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(order.getOrderStatus()).isEqualTo(previous);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void rejectsStatusChangeByAnOwnerOfAnotherKitchen() {
        Order order = order(OrderStatus.CREATED, PaymentMethod.CASH_ON_DELIVERY);

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> service.changeOrderStatus(UUID.randomUUID(), orderId, OrderStatus.CANCELED));

        assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.CREATED);
    }

    @Test
    void reportsMissingOrder() {
        when(orders.findOrderById(orderId)).thenReturn(Optional.empty());

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> service.changeOrderStatus(ownerId, orderId, OrderStatus.PREPARING));

        assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    private Order order(OrderStatus status, PaymentMethod method) {
        User owner = new User();
        ReflectionTestUtils.setField(owner, "id", ownerId);
        Order order = Order.builder().kitchen(Kitchen.builder().owner(owner).build())
                .orderStatus(status).paymentMethod(method).paymentStatus(PaymentStatus.PENDING).build();
        when(orders.findOrderById(orderId)).thenReturn(Optional.of(order));
        return order;
    }
}
