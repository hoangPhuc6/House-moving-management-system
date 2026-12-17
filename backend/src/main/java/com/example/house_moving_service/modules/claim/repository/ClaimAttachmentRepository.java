package com.example.house_moving_service.modules.claim.repository;

import com.example.house_moving_service.modules.claim.entity.ClaimAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface ClaimAttachmentRepository extends JpaRepository<ClaimAttachment, Integer> {

    List<ClaimAttachment> findAllByClaimIdInOrderByIdAsc(Collection<Integer> claimIds);

    long countByClaimId(Integer claimId);
}
