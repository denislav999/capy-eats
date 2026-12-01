package capyeats.order;

import capyeats.address.model.Address;
import capyeats.address.model.AddressType;
import capyeats.address.repository.AddressRepository;
import capyeats.cart.model.Cart;
import capyeats.cart.model.CartItem;
import capyeats.kitchen.model.Kitchen;
import capyeats.kitchen.repository.KitchenRepository;
import capyeats.menu.model.MenuItem;
import capyeats.menu.repository.MenuItemRepository;
import capyeats.order.model.Order;
import capyeats.order.model.OrderStatus;
import capyeats.order.model.PaymentMethod;
import capyeats.order.model.PaymentStatus;
import capyeats.order.repository.OrderRepository;
import capyeats.order.scheduling.StaleOrderCancellationJob;
import capyeats.order.service.CheckoutService;
import capyeats.order.service.OrderService;
import capyeats.user.model.User;
import capyeats.user.model.UserRole;
import capyeats.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestPropertySource(locations = "classpath:capyeats-test.properties")
@Transactional
class OrderFlowIntegrationTest {
    @Autowired private UserRepository users;
    @Autowired private KitchenRepository kitchens;
    @Autowired private MenuItemRepository menuItems;
    @Autowired private AddressRepository addresses;
    @Autowired private OrderRepository orders;
    @Autowired private CheckoutService checkout;
    @Autowired private OrderService orderService;
    @Autowired private StaleOrderCancellationJob cancellationJob;
    @Autowired private JdbcTemplate jdbc;

    @PersistenceContext
    private EntityManager entityManager;

    private User customer;
    private User kitchenOwner;
    private Kitchen kitchen;

    @BeforeEach
    void setUp() {
        customer = user("buyer", UserRole.USER);
        kitchenOwner = user("owner", UserRole.KITCHEN_OWNER);
        kitchen = kitchens.saveAndFlush(Kitchen.builder().name("Kitchen " + UUID.randomUUID())
                .isOpen(true).deliveryFee(new BigDecimal("2.50")).owner(kitchenOwner).build());
    }

    @Test
    void persistsCheckoutSnapshotsAndCountsSpendingOnlyAfterCashIsCollected() {
        var address = addresses.saveAndFlush(Address.builder()
                .user(customer).label("Home").addressType(AddressType.HOME)
                .street("Vitosha").streetNumber("14").apartment("3").postalCode("1000").city("Sofia").build());
        var dish = menuItems.saveAndFlush(MenuItem.builder().kitchen(kitchen).name("Rice bowl")
                .price(new BigDecimal("10.50")).isAvailable(true).build());
        var cart = new Cart();
        cart.getItems().add(new CartItem(dish, 2));
        assertThat(orderService.getAllOrders(customer.getId())).isZero();
        assertThat(orderService.getTotalPrice(customer.getId())).isEqualByComparingTo(BigDecimal.ZERO);

        Order placed = checkout.placeOrder(customer.getId(), address.getId(), cart, new BigDecimal("23.500"));
        UUID orderId = placed.getId();
        entityManager.flush();
        entityManager.clear();

        assertThat(orderService.getOrdersByUserId(customer.getId())).extracting(Order::getId).containsExactly(orderId);
        assertThat(orderService.getOrdersByKitchenId(kitchen.getId())).extracting(Order::getId).containsExactly(orderId);
        var stored = orders.findById(orderId).orElseThrow();
        assertThat(stored.getDeliveryAddress()).isEqualTo("Vitosha 14, apt. 3, 1000 Sofia");
        assertThat(stored.getTotalPrice()).isEqualByComparingTo("23.50");
        assertThat(stored.getDeliveryFee()).isEqualByComparingTo("2.50");
        assertThat(stored.getPaymentMethod()).isEqualTo(PaymentMethod.CASH_ON_DELIVERY);
        assertThat(stored.getOrderStatus()).isEqualTo(OrderStatus.CREATED);
        assertThat(stored.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(stored.getOrderItems()).singleElement().satisfies(item -> {
            assertThat(item.getMenuItem().getId()).isEqualTo(dish.getId());
            assertThat(item.getName()).isEqualTo("Rice bowl");
            assertThat(item.getQuantity()).isEqualTo(2);
            assertThat(item.getUnitPrice()).isEqualByComparingTo("10.50");
            assertThat(item.getTotalPrice()).isEqualByComparingTo("21.00");
        });
        assertThat(orderService.getAllOrders(customer.getId())).isZero();
        assertThat(orderService.getTotalPrice(customer.getId())).isEqualByComparingTo(BigDecimal.ZERO);

        orderService.changeOrderStatus(kitchenOwner.getId(), orderId, OrderStatus.PREPARING);
        orderService.changeOrderStatus(kitchenOwner.getId(), orderId, OrderStatus.DELIVERED);
        entityManager.flush();
        entityManager.clear();

        var delivered = orders.findById(orderId).orElseThrow();
        assertThat(delivered.getOrderStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(delivered.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(orderService.getAllOrders(customer.getId())).isEqualTo(1);
        assertThat(orderService.getTotalPrice(customer.getId())).isEqualByComparingTo("23.50");
        assertThat(orderService.getLast3OrdersByKitchenId(kitchen.getId())).isEmpty();
    }

    @Test
    void cancelsOnlyNewOrdersStrictlyBeforeTheCutoff() {
        Instant cutoff = Instant.parse("2026-01-02T03:00:00Z");
        UUID stale = seedOrder(cutoff.minusSeconds(1), OrderStatus.CREATED, PaymentStatus.PENDING);
        UUID atCutoff = seedOrder(cutoff, OrderStatus.CREATED, PaymentStatus.PENDING);
        UUID recent = seedOrder(cutoff.plusSeconds(1), OrderStatus.CREATED, PaymentStatus.PENDING);
        UUID preparing = seedOrder(cutoff.minusSeconds(5), OrderStatus.PREPARING, PaymentStatus.PENDING);
        UUID delivered = seedOrder(cutoff.minusSeconds(3), OrderStatus.DELIVERED, PaymentStatus.PAID);
        entityManager.clear();

        assertThat(orderService.getLast3OrdersByKitchenId(kitchen.getId()))
                .extracting(Order::getId).containsExactly(recent, atCutoff, stale);
        assertThat(orderService.getNewOrdersCountByKitchenId(kitchen.getId())).isEqualTo(3);
        assertThat(orderService.getPreparingOrdersCountByKitchenId(kitchen.getId())).isEqualTo(1);

        assertThat(orderService.cancelStaleOrders(cutoff)).isEqualTo(1);
        entityManager.clear();

        assertStatus(stale, OrderStatus.CANCELED, PaymentStatus.PENDING);
        assertStatus(atCutoff, OrderStatus.CREATED, PaymentStatus.PENDING);
        assertStatus(recent, OrderStatus.CREATED, PaymentStatus.PENDING);
        assertStatus(preparing, OrderStatus.PREPARING, PaymentStatus.PENDING);
        assertStatus(delivered, OrderStatus.DELIVERED, PaymentStatus.PAID);
        assertThat(orderService.getNewOrdersCountByKitchenId(kitchen.getId())).isEqualTo(2);
        assertThat(orderService.cancelStaleOrders(cutoff)).isZero();
    }

    @Test
    void scheduledCancellationKeepsRecentOrdersAndCancelsStaleOnes() {
        Instant now = Instant.now();
        UUID stale = seedOrder(now.minus(25, ChronoUnit.HOURS), OrderStatus.CREATED, PaymentStatus.PENDING);
        UUID recent = seedOrder(now.minus(23, ChronoUnit.HOURS), OrderStatus.CREATED, PaymentStatus.PENDING);

        cancellationJob.cancelStaleOrders();
        entityManager.clear();

        assertStatus(stale, OrderStatus.CANCELED, PaymentStatus.PENDING);
        assertStatus(recent, OrderStatus.CREATED, PaymentStatus.PENDING);
    }

    private UUID seedOrder(Instant createdAt, OrderStatus status, PaymentStatus payment) {
        Order order = orders.saveAndFlush(Order.builder().user(customer).kitchen(kitchen)
                .totalPrice(BigDecimal.TEN).orderStatus(status).paymentStatus(payment)
                .paymentMethod(PaymentMethod.CASH_ON_DELIVERY).build());
        jdbc.update("update orders set created_at = ? where id = ?", Timestamp.from(createdAt), order.getId());
        return order.getId();
    }

    private void assertStatus(UUID orderId, OrderStatus status, PaymentStatus payment) {
        var order = orders.findById(orderId).orElseThrow();
        assertThat(order.getOrderStatus()).isEqualTo(status);
        assertThat(order.getPaymentStatus()).isEqualTo(payment);
    }

    private User user(String prefix, UserRole role) {
        String username = prefix + UUID.randomUUID().toString().substring(0, 8);
        return users.saveAndFlush(User.builder().username(username).email(username + "@example.test")
                .password("test-password").profilePicture("avatar").active(true).role(role).build());
    }
}
