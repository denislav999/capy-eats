package capyeats.kitchen.service;

import capyeats.kitchen.exception.KitchenNotFoundException;
import capyeats.kitchen.model.Kitchen;
import capyeats.kitchen.repository.KitchenRepository;
import capyeats.review.KitchenRatingSummary;
import capyeats.review.ReviewsClient;
import capyeats.user.model.User;
import capyeats.user.model.UserRole;
import capyeats.user.service.UserService;
import capyeats.web.dto.KitchenOwnerRequest;
import capyeats.web.dto.KitchenSettingsRequest;
import capyeats.web.dto.RegisterUserRequest;
import feign.FeignException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;


@Service
public class KitchenService {
    public static final String KITCHEN_LISTING_CACHE = "kitchenListing";

    private static final String KITCHEN_OWNER_ROLE = "KITCHEN_OWNER";

    private final UserService userService;
    private final KitchenRepository kitchenRepository;
    private final ReviewsClient reviewsClient;

    public KitchenService(UserService userService, KitchenRepository kitchenRepository, ReviewsClient reviewsClient) {
        this.userService = userService;
        this.kitchenRepository = kitchenRepository;
        this.reviewsClient = reviewsClient;
    }

    @Transactional
    @CacheEvict(cacheNames = KITCHEN_LISTING_CACHE, allEntries = true)
    public void registerKitchenOwner(KitchenOwnerRequest kitchenOwnerRequest) {

        RegisterUserRequest registerUserRequest = new RegisterUserRequest();
        registerUserRequest.setUsername(kitchenOwnerRequest.getUsername());
        registerUserRequest.setPassword(kitchenOwnerRequest.getPassword());
        registerUserRequest.setEmail(kitchenOwnerRequest.getEmail());

        User owner = userService.register(registerUserRequest, UserRole.valueOf(KITCHEN_OWNER_ROLE));

        Kitchen kitchen = Kitchen.builder()
                .name(kitchenOwnerRequest.getKitchenName())
                .owner(owner)
                .build();

        kitchenRepository.saveAndFlush(kitchen);
    }

    public boolean existsKitchen(String kitchenName) {
        return kitchenRepository.findByName(kitchenName).isPresent();
    }

    public Kitchen getKitchenByUserId(UUID userId) {
        return kitchenRepository.findByOwner_Id(userId).orElseThrow(KitchenNotFoundException::new);
    }

    public Kitchen getKitchenById(UUID kitchenId) {
        return kitchenRepository.findById(kitchenId)
                .orElseThrow(KitchenNotFoundException::new);
    }

    public boolean existsKitchenName(String kitchenName, UUID ownerId) {
        Optional<Kitchen> kitchen = kitchenRepository.findByName(kitchenName);
        if (kitchen.isPresent()){
            return !kitchen.get().getOwner().getId().equals(ownerId);
        }
        return false;
    }

    @Transactional
    @CacheEvict(cacheNames = KITCHEN_LISTING_CACHE, allEntries = true)
    public void updateSettings(UUID ownerId, KitchenSettingsRequest request) {
        Kitchen kitchen = getKitchenByUserId(ownerId);
        String description = request.getDescription();
        kitchen.setName(request.getName().strip());
        kitchen.setDescription(StringUtils.hasText(description) ? description.strip() : null);
        kitchen.setDeliveryTime(request.getDeliveryTime());
        kitchen.setDeliveryFee(request.getDeliveryFee());
        kitchen.setOpen(request.getOpen());
    }

    @Cacheable(cacheNames = KITCHEN_LISTING_CACHE, sync = true)
    public KitchenListing getKitchenListing() {
        List<Kitchen> kitchens = kitchenRepository.findAll();
        if (kitchens.isEmpty()) {
            return new KitchenListing(List.of(), true);
        }

        try {
            Map<UUID, KitchenRatingSummary> ratings = reviewsClient.getKitchenRatings().stream()
                    .collect(Collectors.toMap(KitchenRatingSummary::kitchenId, Function.identity()));
            return new KitchenListing(toKitchenCards(kitchens, ratings), true);
        } catch (FeignException exception) {
            return new KitchenListing(toKitchenCards(kitchens, Map.of()), false);
        }
    }

    private List<KitchenCard> toKitchenCards(List<Kitchen> kitchens, Map<UUID, KitchenRatingSummary> ratings) {
        return kitchens.stream()
                .map(kitchen -> {
                    KitchenRatingSummary rating = ratings.get(kitchen.getId());
                    return new KitchenCard(kitchen.getId(), kitchen.getName(), kitchen.isOpen(),
                            kitchen.getDeliveryTime(), kitchen.getDeliveryFee(), kitchen.getCreatedAt(),
                            rating == null ? null : rating.averageRating(), rating == null ? 0 : rating.reviewCount());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> getKitchenNames(List<UUID> kitchenIds) {
        return kitchenRepository.findAllById(kitchenIds).stream()
                .collect(Collectors.toMap(Kitchen::getId, Kitchen::getName));
    }

    public record KitchenListing(List<KitchenCard> kitchens, boolean ratingsAvailable) {
    }

    public record KitchenCard(UUID id, String name, boolean open, Integer deliveryTime, BigDecimal deliveryFee,
                              Instant createdAt, Double averageRating, long reviewCount) {
        public boolean hasFreeDelivery() {
            return deliveryFee == null || deliveryFee.signum() == 0;
        }
    }
}
