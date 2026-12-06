package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.Group;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GroupRepository extends JpaRepository<Group, Long> {

    /**
     * Returns the saved groups of an assignment, group 1 first.
     */
    List<Group> findByAssignmentIdAssignmentOrderByGroupNumber(Long idAssignment);

    /**
     * Returns true if the groups of the assignment were already saved.
     */
    boolean existsByAssignmentIdAssignment(Long idAssignment);

    /**
     * Returns how many groups were saved for the assignment.
     */
    long countByAssignmentIdAssignment(Long idAssignment);
}
