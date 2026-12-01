package capyeats.web;

import capyeats.review.ReviewsClient;
import capyeats.security.UserData;
import capyeats.user.model.User;
import capyeats.user.model.UserRole;
import capyeats.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:capyeats-test.properties")
@Transactional
abstract class CapyEatsHttpTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    UserRepository users;

    @MockitoBean
    ReviewsClient reviewsClient;

    User account(String username, UserRole role) {
        return users.saveAndFlush(User.builder()
                .username(username)
                .email(username + "@example.com")
                .password("test-password")
                .profilePicture("/img/default-kitchen-avatar.png")
                .role(role)
                .active(true)
                .build());
    }

    UserData principal(User user) {
        return new UserData(user.getId(), user.getUsername(), user.getPassword(), user.getRole(), user.isActive());
    }
}
