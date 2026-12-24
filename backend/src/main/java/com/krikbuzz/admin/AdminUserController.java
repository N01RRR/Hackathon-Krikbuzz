package com.krikbuzz.admin;

import com.krikbuzz.auth.UserRepository;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** The admin's user list. SecurityConfig allows /api/admin/** for admins only. */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {
    public record BlockRequest(boolean blocked) {
    }

    private final UserRepository users;

    public AdminUserController(UserRepository users) {
        this.users = users;
    }

    @GetMapping
    public List<UserRepository.Account> list() {
        return users.all();
    }

    @PutMapping("/{uid}/blocked")
    public ResponseEntity<?> block(@PathVariable long uid, @RequestBody BlockRequest r) {
        if (!users.setBlocked(uid, r.blocked()))
            return ResponseEntity.status(404).body(Map.of("error", "No fan with that player ID."));
        return ResponseEntity.ok(users.all());
    }
}
