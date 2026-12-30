package kz.tms.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Emails are stored in lower case. */
    Optional<User> findByEmail(String email);
}
