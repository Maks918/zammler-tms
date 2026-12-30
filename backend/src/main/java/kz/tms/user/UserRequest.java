package kz.tms.user;

/** Form of a user. The password is only for a new user, for an existing one it is ignored. */
public record UserRequest(String email, String fullName, String phone, Role role, Long clientId, String password) {
}
