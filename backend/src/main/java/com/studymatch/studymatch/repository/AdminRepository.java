package com.studymatch.studymatch.repository;

import com.studymatch.studymatch.model.Admin;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AdminRepository extends JpaRepository<Admin, Long> {

    Admin findByEmailAdmin(String emailAdmin);

    /**
     * Every administrator, locked until the transaction ends (SELECT ... FOR UPDATE). Used before deleting one:
     * a second deletion at the same time waits here and then counts the administrators that are really left.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Admin a")
    List<Admin> findAllForUpdate();
}
