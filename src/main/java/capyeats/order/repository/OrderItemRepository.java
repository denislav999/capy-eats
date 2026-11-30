package capyeats.order.repository;

import capyeats.order.model.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.UUID;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, UUID> {
    boolean existsByMenuItem_Id(UUID menuItemId);

    boolean existsByMenuItemIsNullAndOrder_Kitchen_IdAndNameAndCreatedAtGreaterThanEqual(
            UUID kitchenId, String name, Instant createdAt);
}
