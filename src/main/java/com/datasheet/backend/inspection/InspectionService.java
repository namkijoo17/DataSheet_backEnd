package com.datasheet.backend.inspection;

import com.datasheet.backend.common.BusinessException;
import com.datasheet.backend.datasheet.Datasheet;
import com.datasheet.backend.datasheet.DatasheetItem;
import com.datasheet.backend.datasheet.DatasheetItemSlot;
import com.datasheet.backend.datasheet.DatasheetRepository;
import com.datasheet.backend.datasheet.InputType;
import com.datasheet.backend.file.InspectionFileService;
import com.datasheet.backend.inspection.dto.InspectionAnswerRequest;
import com.datasheet.backend.inspection.dto.InspectionBasicRequest;
import com.datasheet.backend.inspection.dto.InspectionDetailResponse;
import com.datasheet.backend.inspection.dto.InspectionRecheckRequest;
import com.datasheet.backend.inspection.dto.InspectionRecheckResponse;
import com.datasheet.backend.inspection.dto.InspectionRecheckResultRequest;
import com.datasheet.backend.inspection.dto.InspectionStartRequest;
import com.datasheet.backend.inspection.dto.InspectionSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.core.io.Resource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InspectionService {

	private final InspectionRepository inspectionRepository;
	private final DatasheetRepository datasheetRepository;
	private final InspectionFileService inspectionFileService;

	@Transactional
	public InspectionDetailResponse start(Long userId, InspectionStartRequest request) {
		if (request.getDatasheetId() == null) {
			throw new BusinessException("VALIDATION_ERROR", "데이터시트를 선택해 주세요.", HttpStatus.BAD_REQUEST);
		}
		Datasheet datasheet = datasheetRepository.findById(request.getDatasheetId())
				.orElseThrow(() -> new BusinessException(
						"DATASHEET_NOT_FOUND",
						"데이터시트를 찾을 수 없습니다.",
						HttpStatus.NOT_FOUND
				));

		Inspection inspection = new Inspection(datasheet, userId, request.getMode());
		applyBasic(inspection, request.getMode(), request.getBasic());
		return InspectionDetailResponse.from(inspectionRepository.save(inspection));
	}

	/**
	 * 기본정보·모드를 교체한다. 모드가 바뀌면 입력된 답변을 모두 비우고,
	 * 모드가 같으면(기번·검사자 등 기본정보만 수정) 답변은 유지한다.
	 */
	@Transactional
	public InspectionDetailResponse restart(Long userId, Long id, InspectionStartRequest request) {
		Inspection inspection = requireEditable(userId, id);
		if (inspection.getMode() != request.getMode()) {
			inspection.clearAnswers();
		}
		applyBasic(inspection, request.getMode(), request.getBasic());
		return InspectionDetailResponse.from(inspection);
	}

	@Transactional(readOnly = true)
	public List<InspectionSummaryResponse> list(Long userId, Collection<InspectionStatus> statuses) {
		return inspectionRepository.findByUserAndStatuses(userId, statuses).stream()
				.map(this::toSummary)
				.toList();
	}

	/** 보류: 검사 상태를 보류(ON_HOLD)로 바꾼다. 입력한 내용은 그대로 보관된다. */
	@Transactional
	public InspectionDetailResponse hold(Long userId, Long id) {
		Inspection inspection = requireEditable(userId, id);
		inspection.hold();
		return InspectionDetailResponse.from(inspection);
	}

	/** 보류된 검사를 이어하기: 진행 중(IN_PROGRESS)으로 되돌린다. */
	@Transactional
	public InspectionDetailResponse resume(Long userId, Long id) {
		Inspection inspection = requireEditable(userId, id);
		inspection.resume();
		return InspectionDetailResponse.from(inspection);
	}

	@Transactional(readOnly = true)
	public InspectionDetailResponse detail(Long userId, Long id) {
		return InspectionDetailResponse.from(requireOwned(userId, id));
	}

	/** 항목 1개 저장. 내용이 모두 비어 있으면 기존 답변을 삭제한다. */
	@Transactional
	public void saveAnswer(Long userId, Long id, Long itemId, InspectionAnswerRequest request) {
		Inspection inspection = requireEditable(userId, id);
		InspectionAnswer answer = inspection.findAnswer(itemId);
		boolean empty = isEmpty(request);

		if (empty) {
			if (answer != null) {
				inspection.removeAnswer(answer);
				inspection.touch();
			}
			return;
		}

		if (answer == null) {
			answer = inspection.addAnswer(itemId);
		}
		boolean skipped = request.isSkipped();
		answer.apply(
				skipped,
				skipped ? null : blankToNull(request.getValue()),
				skipped ? null : request.getSlotIndex(),
				skipped ? null : request.getJudgment(),
				skipped ? null : request.getSlotValues(),
				skipped ? null : request.getNgAction(),
				request.getNgOccurredAt(),
				skipped ? null : blankToNull(request.getNgReason())
		);
		inspection.touch();
	}

	/**
	 * 항목 재검사 사유(와 이전 값 요약)를 기록한다.
	 * 이전값 초기화(keepPrevious=false)면 저장돼 있던 해당 항목 답변도 함께 지우고,
	 * 이전값 유지(keepPrevious=true)면 답변을 그대로 둔다.
	 * (답변 삭제는 화면의 자동 저장으로도 이뤄지지만, 이력과 삭제가 어긋나지 않도록 함께 처리한다.)
	 */
	@Transactional
	public InspectionRecheckResponse recordRecheck(
			Long userId,
			Long id,
			Long itemId,
			InspectionRecheckRequest request
	) {
		Inspection inspection = requireEditable(userId, id);
		InspectionRecheck recheck = inspection.addRecheck(
				itemId,
				blankToNull(request.getItemLabel()),
				request.getReason().trim(),
				blankToNull(request.getPreviousSummary()),
				request.isKeepPrevious()
		);
		if (!request.isKeepPrevious()) {
			InspectionAnswer answer = inspection.findAnswer(itemId);
			if (answer != null) {
				inspection.removeAnswer(answer);
			}
		}
		inspectionRepository.flush();
		return InspectionRecheckResponse.from(recheck);
	}

	/** 재검사 후 입력된 값(요약)을 가장 최근 재검사 이력에 기록한다. (이전/이후 값 비교용) */
	@Transactional
	public InspectionRecheckResponse recordRecheckResult(
			Long userId,
			Long id,
			Long itemId,
			InspectionRecheckResultRequest request
	) {
		Inspection inspection = requireEditable(userId, id);
		InspectionRecheck recheck = inspection.findLatestRecheck(itemId);
		if (recheck == null) {
			throw new BusinessException(
					"RECHECK_NOT_FOUND",
					"재검사 이력을 찾을 수 없습니다.",
					HttpStatus.NOT_FOUND
			);
		}
		recheck.updateAfterSummary(blankToNull(request.getAfterSummary()));
		inspection.touch();
		return InspectionRecheckResponse.from(recheck);
	}

	/** 검사를 완료하고, 입력값이 채워진 결과 PDF 를 파일 보관함에 저장한다. */
	@Transactional
	public InspectionDetailResponse complete(
			Long userId,
			Long id,
			MultipartFile file,
			String fileName,
			int okCount,
			int ngCount,
			int skipCount
	) {
		Inspection inspection = requireEditable(userId, id);
		String storedName = inspectionFileService.storePdf(file);
		try {
			inspection.complete(
					Math.max(okCount, 0),
					Math.max(ngCount, 0),
					Math.max(skipCount, 0),
					sanitizeFileName(fileName, id),
					storedName
			);
			inspectionRepository.flush();
			return InspectionDetailResponse.from(inspection);
		} catch (RuntimeException ex) {
			inspectionFileService.deleteIfExists(storedName);
			throw ex;
		}
	}

	/** 완료된 검사의 결과 PDF (본인 검사만) */
	@Transactional(readOnly = true)
	public ResultFile loadResultFile(Long userId, Long id) {
		Inspection inspection = requireOwned(userId, id);
		if (inspection.getStoredFileName() == null) {
			throw new BusinessException(
					"FILE_NOT_FOUND",
					"저장된 결과 파일이 없습니다.",
					HttpStatus.NOT_FOUND
			);
		}
		Resource resource = inspectionFileService.load(inspection.getStoredFileName());
		return new ResultFile(resource, inspection.getFileName());
	}

	public record ResultFile(Resource resource, String fileName) {
	}

	@Transactional
	public void discard(Long userId, Long id) {
		Inspection inspection = requireEditable(userId, id);
		inspectionRepository.delete(inspection);
	}

	private static String sanitizeFileName(String fileName, Long id) {
		String name = fileName == null ? "" : fileName.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
		if (name.isEmpty()) {
			name = "inspection_" + id;
		}
		if (!name.toLowerCase().endsWith(".pdf")) {
			name = name + ".pdf";
		}
		return name.length() > 255 ? name.substring(name.length() - 255) : name;
	}

	private void applyBasic(Inspection inspection, InspectionMode mode, InspectionBasicRequest basic) {
		inspection.updateBasic(
				mode,
				blankToNull(basic.getSerialNo()),
				blankToNull(basic.getUnit()),
				blankToNull(basic.getLine()),
				basic.getInspectDate(),
				blankToNull(basic.getInspector()),
				blankToNull(basic.getInspectorChangeReason()),
				blankToNull(basic.getTemperature()),
				blankToNull(basic.getHumidity()),
				basic.getParts()
		);
	}

	private Inspection requireOwned(Long userId, Long id) {
		return inspectionRepository.findOwnedWithAnswers(id, userId)
				.orElseThrow(() -> new BusinessException(
						"INSPECTION_NOT_FOUND",
						"검사를 찾을 수 없습니다.",
						HttpStatus.NOT_FOUND
				));
	}

	private Inspection requireEditable(Long userId, Long id) {
		Inspection inspection = requireOwned(userId, id);
		if (!inspection.isEditable()) {
			throw new BusinessException(
					"INSPECTION_NOT_EDITABLE",
					"이미 완료된 검사는 수정할 수 없습니다.",
					HttpStatus.CONFLICT
			);
		}
		return inspection;
	}

	private InspectionSummaryResponse toSummary(Inspection inspection) {
		Map<Long, DatasheetItem> itemsById = inspection.getDatasheet().getItems().stream()
				.collect(Collectors.toMap(
						DatasheetItem::getId,
						Function.identity(),
						(existing, ignored) -> existing
				));
		Map<Long, InspectionAnswer> answersByItemId = inspection.getAnswers().stream()
				.collect(Collectors.toMap(
						InspectionAnswer::getDatasheetItemId,
						Function.identity(),
						(existing, ignored) -> existing
				));
		// 검사 화면과 같이, 사양 조건에 맞지 않아 숨긴 항목은 진행률에서 뺀다
		Set<Long> inspectionItemIds = itemsById.values().stream()
				.filter(InspectionService::isInspectionItem)
				.filter(item -> isItemActive(item, itemsById, answersByItemId))
				.map(DatasheetItem::getId)
				.collect(Collectors.toSet());
		// 디버깅 모드: 선택하지 않은 항목(SKIP)은 진행률 분모·분자에서 뺀다
		boolean debugMode = inspection.getMode() == InspectionMode.DEBUG;
		long skippedCount = inspection.getAnswers().stream()
				.filter(answer -> inspectionItemIds.contains(answer.getDatasheetItemId()))
				.filter(InspectionAnswer::isSkipped)
				.count();
		int totalCount = debugMode
				? (int) (inspectionItemIds.size() - skippedCount)
				: inspectionItemIds.size();
		int answered = (int) inspection.getAnswers().stream()
				.filter(answer -> inspectionItemIds.contains(answer.getDatasheetItemId()))
				.filter(answer -> !(debugMode && answer.isSkipped()))
				.filter(InspectionAnswer::hasContent)
				.count();

		return InspectionSummaryResponse.builder()
				.id(inspection.getId())
				.datasheetId(inspection.getDatasheet().getId())
				.datasheetName(inspection.getDatasheet().getName())
				.serialNo(inspection.getSerialNo())
				.unit(inspection.getUnit())
				.inspector(inspection.getInspector())
				.mode(inspection.getMode().name())
				.status(inspection.getStatus().name())
				.answeredCount(answered)
				.totalCount(totalCount)
				.result(inspection.getResult())
				.okCount(inspection.getOkCount())
				.ngCount(inspection.getNgCount())
				.skipCount(inspection.getSkipCount())
				.fileName(inspection.getFileName())
				.updatedAt(inspection.getUpdatedAt())
				.completedAt(inspection.getCompletedAt())
				.build();
	}

	/** 프론트(inspection-sequence.ts)와 같은 규칙 */
	private static boolean isInspectionItem(DatasheetItem item) {
		if ("검사 항목".equals(item.getGroupName())) {
			return true;
		}
		if ("기본정보".equals(item.getGroupName())) {
			return false;
		}
		return item.isInspectionItem();
	}

	/** 프론트(active-when.ts)와 같은 규칙. 조건이 없으면 항상 대상 */
	private static boolean isItemActive(
			DatasheetItem item,
			Map<Long, DatasheetItem> itemsById,
			Map<Long, InspectionAnswer> answersByItemId
	) {
		if (item.getActiveWhenItemId() == null || item.getActiveWhenSlotIndex() == null) {
			return true;
		}
		DatasheetItem source = itemsById.get(item.getActiveWhenItemId());
		if (source == null) {
			return true;
		}
		return selectedSlotIndexes(source, answersByItemId.get(source.getId()))
				.contains(item.getActiveWhenSlotIndex());
	}

	private static List<Integer> selectedSlotIndexes(DatasheetItem item, InspectionAnswer answer) {
		if (answer == null || answer.isSkipped()) {
			return List.of();
		}
		if (item.getInputType() == InputType.CHECK) {
			List<Integer> selected = new ArrayList<>();
			for (DatasheetItemSlot slot : item.getSlots()) {
				String value = answer.getSlotValues().get(slot.getSlotIndex());
				if (value != null && !value.isBlank()) {
					selected.add(slot.getSlotIndex());
				}
			}
			return selected;
		}
		if (answer.getSlotIndex() == null) {
			return List.of();
		}
		return List.of(answer.getSlotIndex());
	}

	private static boolean isEmpty(InspectionAnswerRequest request) {
		if (request.isSkipped()) {
			return false;
		}
		if (request.getValue() != null && !request.getValue().isBlank()) {
			return false;
		}
		if (request.getSlotIndex() != null || request.getJudgment() != null) {
			return false;
		}
		return request.getSlotValues() == null
				|| request.getSlotValues().values().stream().allMatch(v -> v == null || v.isBlank());
	}

	private static String blankToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}
}
