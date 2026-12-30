package kz.tms.user;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    @EntityGraph(attributePaths = "client")
    List<User> findAllByOrderByFullNameAscIdAsc();

    /** Emails are stored in lower case. */
    Optional<User> findByEmail(String email);

    List<User> findByRoleAndActiveTrueOrderByFullNameAscIdAsc(Role role);
}
