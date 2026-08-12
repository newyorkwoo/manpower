package com.manpower.organizations;

import static org.assertj.core.api.Assertions.assertThat;

import com.manpower.AbstractIntegrationTest;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class DepartmentRepositoryTest extends AbstractIntegrationTest {

    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;

    @Test
    void subtreeIdsIncludesTheDepartmentItselfAndAllDescendants() {
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("LE-TREE", "Tree Co", "12345678"));

        Department root = departmentRepository.save(new Department(legalEntity, "ROOT", "Root"));
        Department child = new Department(legalEntity, "CHILD", "Child");
        child.setParent(root);
        child = departmentRepository.save(child);
        Department grandchild = new Department(legalEntity, "GRANDCHILD", "Grandchild");
        grandchild.setParent(child);
        grandchild = departmentRepository.save(grandchild);
        Department unrelated = departmentRepository.save(new Department(legalEntity, "UNRELATED", "Unrelated"));

        var ids = departmentRepository.subtreeIds(root.getId());

        assertThat(ids).containsExactlyInAnyOrder(root.getId(), child.getId(), grandchild.getId());
        assertThat(ids).doesNotContain(unrelated.getId());
    }

    @Test
    void subtreeIdsOfALeafDepartmentIsJustItself() {
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("LE-LEAF", "Leaf Co", "87654321"));
        Department leaf = departmentRepository.save(new Department(legalEntity, "LEAF", "Leaf"));

        assertThat(departmentRepository.subtreeIds(leaf.getId())).containsExactly(leaf.getId());
    }

    @Test
    void subtreeIdsOfAnUnknownDepartmentIsEmpty() {
        assertThat(departmentRepository.subtreeIds(UUID.randomUUID())).isEmpty();
    }
}
