package com.vasantham.finance.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Picks the branch for a request: the id sent by the UI, otherwise the configured default. */
@Component
public class BranchResolver {

    private final long defaultBranchId;

    public BranchResolver(@Value("${app.default-branch-id}") long defaultBranchId) {
        this.defaultBranchId = defaultBranchId;
    }

    public long resolve(Long requestedBranchId) {
        return requestedBranchId != null ? requestedBranchId : defaultBranchId;
    }
}
