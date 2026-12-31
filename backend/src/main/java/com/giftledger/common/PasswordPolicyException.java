package com.giftledger.common;

import java.util.List;

/**
 * 口令不合规：把「哪条规则、密码里第几位」带回前端，由前端标红提示。
 * 注意：异常里绝不放密码明文或命中片段，避免片段随响应体、日志落到磁盘。
 */
public class PasswordPolicyException extends BizException {

    private final transient List<PasswordPolicy.Violation> violations;

    public PasswordPolicyException(List<PasswordPolicy.Violation> violations) {
        super(400, "密码不符合要求");
        this.violations = List.copyOf(violations);
    }

    public List<PasswordPolicy.Violation> getViolations() {
        return violations;
    }
}
