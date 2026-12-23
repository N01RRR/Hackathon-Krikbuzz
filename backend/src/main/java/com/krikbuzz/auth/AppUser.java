package com.krikbuzz.auth;

import java.util.UUID;

public record AppUser(UUID id, String email, String name, String passwordHash, String role, boolean emailConfirmed) {
}
