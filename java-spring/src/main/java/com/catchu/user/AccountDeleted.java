package com.catchu.user;

import java.util.UUID;

/**
 * Published inside the transaction that deletes an account, before the user row is removed.
 * Modules that keep data about people react by removing it, so nothing refers to the user afterwards.
 * Listeners run in the same transaction: if one fails, the account is not deleted.
 */
public record AccountDeleted(UUID userId) {}
