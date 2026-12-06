package com.gilchingu.member;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.gilchingu.barrier.BarrierRepository;
import com.gilchingu.report.PhotoStorage;
import com.gilchingu.report.Report;
import com.gilchingu.report.ReportRepository;
import com.gilchingu.saved.RecentRouteRepository;
import com.gilchingu.saved.SavedPlaceRepository;
import com.gilchingu.saved.SavedRouteRepository;
import com.gilchingu.slope.VerifiedSlopeRepository;

/**
 * 회원 탈퇴.
 * - 이동 조건·저장 장소·저장 경로·최근 경로: 모두 지운다.
 * - 제보: 이동장벽이나 확인된 경사의 근거가 된 제보는 누가 보냈는지와 사진을 지우고 남긴다.
 *   그 밖의 제보(접수·확인 중·반영 안 함)는 사진과 함께 지운다.
 * - 이 회원이 관리자로 처리한 제보는 처리자 칸만 비운다.
 * 사진 파일은 DB 가 다 지워진 뒤(커밋 후)에 지운다. 중간에 실패해도 사진만 사라지는 일이 없게.
 */
@Service
public class WithdrawalService {

    private final MemberService memberService;
    private final MemberRepository memberRepository;
    private final MoveConditionRepository conditionRepository;
    private final SavedPlaceRepository placeRepository;
    private final SavedRouteRepository routeRepository;
    private final RecentRouteRepository recentRepository;
    private final ReportRepository reportRepository;
    private final BarrierRepository barrierRepository;
    private final VerifiedSlopeRepository verifiedSlopeRepository;
    private final PhotoStorage photoStorage;

    public WithdrawalService(MemberService memberService, MemberRepository memberRepository,
                             MoveConditionRepository conditionRepository, SavedPlaceRepository placeRepository,
                             SavedRouteRepository routeRepository, RecentRouteRepository recentRepository,
                             ReportRepository reportRepository, BarrierRepository barrierRepository,
                             VerifiedSlopeRepository verifiedSlopeRepository, PhotoStorage photoStorage) {
        this.memberService = memberService;
        this.memberRepository = memberRepository;
        this.conditionRepository = conditionRepository;
        this.placeRepository = placeRepository;
        this.routeRepository = routeRepository;
        this.recentRepository = recentRepository;
        this.reportRepository = reportRepository;
        this.barrierRepository = barrierRepository;
        this.verifiedSlopeRepository = verifiedSlopeRepository;
        this.photoStorage = photoStorage;
    }

    @Transactional
    public void withdraw(Long memberId) {
        Member member = memberService.get(memberId);

        conditionRepository.deleteByMemberId(memberId);
        placeRepository.deleteByMemberId(memberId);
        routeRepository.deleteByMemberId(memberId);
        recentRepository.deleteByMemberId(memberId);

        List<String> photos = new ArrayList<>();
        for (Report report : reportRepository.findByMemberId(memberId)) {
            if (report.getPhotoPath() != null) {
                photos.add(report.getPhotoPath());
            }
            if (isUsedAsEvidence(report)) {
                report.anonymize();
            } else {
                reportRepository.delete(report);
            }
        }
        reportRepository.findByHandlerId(memberId).forEach(Report::clearHandler);

        memberRepository.delete(member);
        deletePhotosAfterCommit(photos);
    }

    private boolean isUsedAsEvidence(Report report) {
        return barrierRepository.existsByReportId(report.getId())
                || verifiedSlopeRepository.existsByReportId(report.getId());
    }

    private void deletePhotosAfterCommit(List<String> photos) {
        if (photos.isEmpty()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                photos.forEach(photoStorage::delete);
            }
        });
    }
}
