package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.core.domain.user.Role;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.user.UserStatus;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ContextConfiguration(classes = UserTagJpaTestConfiguration.class)
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
class UserTagJpaRepositoryTest {

    @Autowired
    private UserTagRepository userTagRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void 같은_owner의_정확히_같은_name_unique가_중복을_거부한다() {
        UserEntity owner = persistUser("owner-1");
        userTagRepository.saveAndFlush(UserTagEntity.create(owner, "Jazz"));

        assertThatThrownBy(() -> userTagRepository.saveAndFlush(
                UserTagEntity.create(owner, "Jazz")
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 같은_owner도_입력값이_다른_name은_별도로_저장한다() {
        UserEntity owner = persistUser("variant-owner");

        userTagRepository.saveAllAndFlush(List.of(
                UserTagEntity.create(owner, "Jazz"),
                UserTagEntity.create(owner, "jazz"),
                UserTagEntity.create(owner, "  Jazz  ")
        ));

        assertThat(userTagRepository.count()).isEqualTo(3L);
    }

    @Test
    void 다른_owner는_정확히_같은_name을_각자_저장한다() {
        UserEntity firstOwner = persistUser("owner-1");
        UserEntity secondOwner = persistUser("owner-2");

        userTagRepository.saveAllAndFlush(List.of(
                UserTagEntity.create(firstOwner, "Jazz"),
                UserTagEntity.create(secondOwner, "Jazz")
        ));

        assertThat(userTagRepository.count()).isEqualTo(2L);
    }

    @Test
    void 존재하지_않는_owner_FK를_거부한다() {
        assertThatThrownBy(() -> entityManager.getEntityManager().createNativeQuery("""
                insert into user_tag
                    (user_id, name, created_at, updated_at)
                values
                    (999999, 'Jazz', current_timestamp, current_timestamp)
                """).executeUpdate())
                .isInstanceOf(PersistenceException.class);
    }

    private UserEntity persistUser(String userKey) {
        UserEntity user = UserEntity.builder()
                .userKey(userKey)
                .email(userKey + "@test.com")
                .nickname(userKey)
                .role(Role.ROLE_USER)
                .userStatus(UserStatus.ACTIVE)
                .build();
        return entityManager.persistAndFlush(user);
    }
}
