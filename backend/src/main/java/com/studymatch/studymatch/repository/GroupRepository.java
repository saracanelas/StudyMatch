package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.Group;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GroupRepository extends JpaRepository<Group, Long> {

    /**
     * Returns the saved groups of a curricular unit, group 1 first.
     */
    List<Group> findByCurricularUnitIdUnitOrderByGroupNumber(Long idUnit);

    /**
     * Returns true if the groups of the unit were already saved.
     */
    boolean existsByCurricularUnitIdUnit(Long idUnit);
}
