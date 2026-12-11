package org.allright.serverprocurement.global.auth;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ProcurementPermission {

    public static void requireHq(String role) {
        if (!Role.ADMIN.name().equals(role) && !Role.HQ_MANAGER.name().equals(role)
                && !Role.HQ_STAFF.name().equals(role)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }

    public static void requireHqManager(String role) {
        if (!Role.ADMIN.name().equals(role) && !Role.HQ_MANAGER.name().equals(role)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }
}
