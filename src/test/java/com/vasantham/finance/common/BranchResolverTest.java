package com.vasantham.finance.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BranchResolverTest {

    private final BranchResolver resolver = new BranchResolver(1);

    @Test
    void usesTheDefaultWhenNoneIsSent() {
        assertEquals(1, resolver.resolve(null));
    }

    @Test
    void usesTheRequestedBranch() {
        assertEquals(7, resolver.resolve(7L));
    }
}
