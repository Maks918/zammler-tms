package kz.tms.user;

import kz.tms.auth.ValidPassword;

public record ResetPasswordRequest(@ValidPassword String password) {
}
