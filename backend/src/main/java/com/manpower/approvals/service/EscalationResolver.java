package com.manpower.approvals.service;

import com.manpower.accounts.entity.User;
import com.manpower.approvals.repository.ApproverDelegationRepository;
import com.manpower.employees.entity.Employee;
import com.manpower.organizations.entity.Department;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class EscalationResolver {

    private final ApproverDelegationRepository approverDelegationRepository;

    public EscalationResolver(ApproverDelegationRepository approverDelegationRepository) {
        this.approverDelegationRepository = approverDelegationRepository;
    }

    public record ChainLink(User approver, User delegatedFrom) {
    }

    private Optional<User> resolveDepartmentManager(Department department) {
        if (department == null) {
            return Optional.empty();
        }
        Employee managerEmployee = department.getManager();
        if (managerEmployee == null || managerEmployee.getUser() == null) {
            return Optional.empty();
        }
        return Optional.of(managerEmployee.getUser());
    }

    public User resolveDepartmentManagerApprover(Employee employee) {
        return resolveDepartmentManager(employee.getDepartment())
                .orElseThrow(() -> new ApprovalResolutionException("找不到可簽核的部門主管，請聯繫系統管理者。"));
    }

    public Optional<User> resolveActiveDelegate(User approver, LocalDate asOf) {
        return approverDelegationRepository.findActiveForDelegator(approver.getId(), asOf).stream()
                .findFirst()
                .map(com.manpower.approvals.entity.ApproverDelegation::getDelegate);
    }

    /**
     * Walks Department.parent upward from the employee's own department, resolving
     * each level's manager (substituting an active delegate if one exists), up to
     * maxLevels. Stops early -- not an error -- if a level has no manager, no login
     * account, or resolves to the same person already in the chain (cycle guard /
     * avoids the same person signing twice). An entirely empty chain IS an error: no
     * one at all could approve this request.
     */
    public List<ChainLink> resolveEscalationChain(Employee employee, int maxLevels) {
        List<ChainLink> chain = new ArrayList<>();
        Department department = employee.getDepartment();
        Set<UUID> seenManagerIds = new HashSet<>();

        while (department != null && chain.size() < maxLevels) {
            Optional<User> managerOpt = resolveDepartmentManager(department);
            if (managerOpt.isEmpty() || seenManagerIds.contains(managerOpt.get().getId())) {
                break;
            }
            User manager = managerOpt.get();
            seenManagerIds.add(manager.getId());

            Optional<User> delegate = resolveActiveDelegate(manager, LocalDate.now());
            User actualApprover = delegate.orElse(manager);
            chain.add(new ChainLink(actualApprover, delegate.isPresent() ? manager : null));
            department = department.getParent();
        }

        if (chain.isEmpty()) {
            throw new ApprovalResolutionException("找不到可簽核的部門主管，請聯繫系統管理者。");
        }
        return chain;
    }
}
