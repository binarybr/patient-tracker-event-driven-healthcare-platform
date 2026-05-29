package com.patienttracker.doctor.repository;

import com.patienttracker.doctor.domain.Doctor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Doctor persistence. {@code DeletedFalse} finders implement soft-delete; {@code ApprovedTrue}
 * narrows to doctors who have passed the approval workflow. {@link #search} is a single nullable
 * filter query: each {@code :param IS NULL OR ...} clause is skipped when its argument is null,
 * so one query serves any combination of name/speciality/hospital and the approved-only toggle.
 */
public interface DoctorRepository extends JpaRepository<Doctor, Long> {
    List<Doctor> findByDeletedFalse();
    Optional<Doctor> findByIdAndDeletedFalse(Long id);
    List<Doctor> findByApprovedTrueAndDeletedFalse();

    @Query("""
            SELECT d FROM Doctor d
            WHERE d.deleted = false
              AND (:approvedOnly = false OR d.approved = true)
              AND (:name        IS NULL OR LOWER(d.name)       LIKE LOWER(CONCAT('%', :name, '%')))
              AND (:speciality  IS NULL OR LOWER(d.speciality) = LOWER(:speciality))
              AND (:hospital    IS NULL OR LOWER(d.hospital)   LIKE LOWER(CONCAT('%', :hospital, '%')))
            """)
    Page<Doctor> search(@Param("name") String name,
                        @Param("speciality") String speciality,
                        @Param("hospital") String hospital,
                        @Param("approvedOnly") boolean approvedOnly,
                        Pageable pageable);
}
