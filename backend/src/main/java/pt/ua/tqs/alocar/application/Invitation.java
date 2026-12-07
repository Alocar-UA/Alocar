package pt.ua.tqs.alocar.application;

import pt.ua.tqs.alocar.domain.Account;

/** BR12: an invited account and its activation token, which is only known at this moment. */
public record Invitation(Account account, String activationToken) {}
