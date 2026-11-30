package capyeats.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record WriteReviewRequest(
        @NotNull(message = "Choose a rating.")
        @Min(value = 1, message = "Choose a rating from 1 to 5.")
        @Max(value = 5, message = "Choose a rating from 1 to 5.")
        Integer rating,
        @Size(max = 500, message = "Keep your comment to 500 characters or fewer.")
        String comment
) {
}
