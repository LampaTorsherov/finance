package com.github.romanqed.finance;

import org.junit.jupiter.api.Test;

import static com.github.romanqed.finance.TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class StoredUserServiceTest {
    @Test
    void registersAndAuthenticatesMultipleUsers() {
        var f = new Fixture();
        var user = f.users.register("User_1-2", "password");
        assertEquals("User_1-2", user.login());
        assertEquals(NOW, user.createdAt());
        assertEquals("test:password", user.password());
        assertSame(user, f.users.get(user.login()));
        assertSame(user, f.users.login(user.login(), "password"));
        assertEquals(ALICE, f.users.login(ALICE, "secret").login());
        assertEquals(BOB, f.users.login(BOB, "secret").login());
        assertNull(f.users.get("missing"));
    }

    @Test
    void rejectsInvalidLogins() {
        var f = new Fixture();
        for (var login : new String[]{null, "", " ", "_alice", "-alice", "a b", "a/b", "я", "a".repeat(65)}) {
            assertThrows(IllegalArgumentException.class, () -> f.users.register(login, "pw"), login);
        }
        assertEquals(2, f.userStore.table.size());
    }

    @Test
    void acceptsBoundaryAndCaseSensitiveLogins() {
        var f = new Fixture();
        assertEquals("1", f.users.register("1", "pw").login());
        assertEquals(64, f.users.register("a".repeat(64), "pw").login().length());
        assertEquals("Alice", f.users.register("Alice", "pw").login());
    }

    @Test
    void rejectsBlankPasswordsAndDuplicateUsers() {
        var f = new Fixture();
        for (var password : new String[]{null, "", " \t"}) {
            assertThrows(IllegalArgumentException.class, () -> f.users.register("new", password));
        }
        assertThrows(IllegalArgumentException.class, () -> f.users.register(ALICE, "other"));
        assertEquals("test:secret", f.users.get(ALICE).password());
        assertNull(f.users.get("new"));
    }

    @Test
    void rejectsInvalidCredentials() {
        var f = new Fixture();
        assertThrows(IllegalArgumentException.class, () -> f.users.login(null, "secret"));
        assertThrows(IllegalArgumentException.class, () -> f.users.login("missing", "secret"));
        assertThrows(IllegalArgumentException.class, () -> f.users.login(ALICE, null));
        assertThrows(IllegalArgumentException.class, () -> f.users.login(ALICE, "wrong"));
    }
}
