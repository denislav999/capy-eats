package capyeats.menu.service;

import capyeats.kitchen.model.Kitchen;
import capyeats.menu.model.MenuItem;
import capyeats.menu.repository.MenuItemRepository;
import capyeats.order.repository.OrderItemRepository;
import capyeats.web.dto.MenuItemRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MenuItemServiceTest {

    private final UUID kitchenId = UUID.randomUUID();
    private final UUID itemId = UUID.randomUUID();

    @Mock
    private MenuItemRepository menuItems;

    @Mock
    private OrderItemRepository orderItems;

    private MenuItemService service;

    @BeforeEach
    void setUp() {
        service = new MenuItemService(menuItems, orderItems);
    }

    @Test
    void createsDishInTheRequestedKitchenWithATrimmedName() {
        Kitchen kitchen = Kitchen.builder().build();
        ReflectionTestUtils.setField(kitchen, "id", kitchenId);
        when(menuItems.save(any(MenuItem.class))).thenAnswer(call -> call.getArgument(0));

        service.createMenuItem(kitchen, new MenuItemRequest("  Rice bowl  ", new BigDecimal("9.50"), true));

        var saved = ArgumentCaptor.forClass(MenuItem.class);
        verify(menuItems).save(saved.capture());
        assertThat(saved.getValue().getKitchen()).isSameAs(kitchen);
        assertThat(saved.getValue().getName()).isEqualTo("Rice bowl");
        assertThat(saved.getValue().getPrice()).isEqualByComparingTo("9.50");
        assertThat(saved.getValue().isAvailable()).isTrue();
    }

    @Test
    void updatesOwnedDishAndCanHideItFromCustomers() {
        MenuItem dish = ownedDish();

        service.updateMenuItem(kitchenId, itemId, new MenuItemRequest("  Vegetable bowl ", new BigDecimal("8.00"), false));

        assertThat(dish.getName()).isEqualTo("Vegetable bowl");
        assertThat(dish.getPrice()).isEqualByComparingTo("8.00");
        assertThat(dish.isAvailable()).isFalse();
    }

    @Test
    void rejectsAnItemOutsideTheKitchen() {
        assertThatThrownBy(() -> service.getMenuItem(kitchenId, itemId))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void preventsDeletionWhenAnOrderReferencesTheDish() {
        ownedDish();
        when(orderItems.existsByMenuItem_Id(itemId)).thenReturn(true);

        assertThat(service.deleteMenuItem(kitchenId, itemId)).isFalse();
        verify(menuItems, never()).delete(any(MenuItem.class));
    }

    @Test
    void preventsDeletionWhenALegacyOrderMatchesTheDish() {
        MenuItem dish = ownedDish();
        when(orderItems.existsByMenuItemIsNullAndOrder_Kitchen_IdAndNameAndCreatedAtGreaterThanEqual(
                kitchenId, dish.getName(), dish.getCreatedAt())).thenReturn(true);

        assertThat(service.deleteMenuItem(kitchenId, itemId)).isFalse();
        verify(menuItems, never()).delete(any(MenuItem.class));
    }

    @Test
    void deletesAnUnreferencedDish() {
        MenuItem dish = ownedDish();

        assertThat(service.deleteMenuItem(kitchenId, itemId)).isTrue();
        verify(menuItems).delete(dish);
    }

    @Test
    void listsAllDishesForOwnersAndOnlyAvailableDishesForCustomers() {
        MenuItem available = MenuItem.builder().name("Available").isAvailable(true).build();
        MenuItem hidden = MenuItem.builder().name("Hidden").isAvailable(false).build();
        when(menuItems.findAllByKitchenId_OrderByCreatedAtAsc(kitchenId)).thenReturn(List.of(available, hidden));
        when(menuItems.findAllByKitchen_IdAndIsAvailableTrueOrderByCreatedAtAsc(kitchenId)).thenReturn(List.of(available));
        when(menuItems.countAllByIsAvailableTrueAndKitchen_Id(kitchenId)).thenReturn(1);

        assertThat(service.getAllMenuItems(kitchenId)).containsExactly(available, hidden);
        assertThat(service.getAvailableMenuItems(kitchenId)).containsExactly(available);
        assertThat(service.getActiveDishesCount(kitchenId)).isEqualTo(1);
    }

    private MenuItem ownedDish() {
        MenuItem dish = MenuItem.builder().name("Rice bowl").isAvailable(true).build();
        ReflectionTestUtils.setField(dish, "createdAt", Instant.EPOCH);
        when(menuItems.findByIdAndKitchen_Id(itemId, kitchenId)).thenReturn(Optional.of(dish));
        return dish;
    }
}
