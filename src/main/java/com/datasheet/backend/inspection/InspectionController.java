package com.datasheet.backend.inspection;

import com.datasheet.backend.inspection.dto.InspectionAnswerRequest;
import com.datasheet.backend.inspection.dto.InspectionDetailResponse;
import com.datasheet.backend.inspection.dto.InspectionRecheckRequest;
import com.datasheet.backend.inspection.dto.InspectionRecheckResponse;
import com.datasheet.backend.inspection.dto.InspectionRecheckResultRequest;
import com.datasheet.backend.inspection.dto.InspectionStartRequest;
import com.datasheet.backend.inspection.dto.InspectionSummaryResponse;
import com.datasheet.backend.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "Inspection", description = "검사 진행·항목별 저장 API")
@RestController
@RequestMapping("/api/inspections")
@RequiredArgsConstructor
public class InspectionController {

	private final InspectionService inspectionService;

	@Operation(summary = "검사 시작", description = "기본정보·모드로 진행 중(IN_PROGRESS) 검사를 생성합니다.")
	@PostMapping
	public ResponseEntity<InspectionDetailResponse> start(
			@AuthenticationPrincipal CustomUserDetails principal,
			@Valid @RequestBody InspectionStartRequest request
	) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(inspectionService.start(principal.getUser().getId(), request));
	}

	@Operation(summary = "내 검사 목록", description = "기본값은 진행 중(IN_PROGRESS) 검사입니다. status 는 쉼표로 여러 개(IN_PROGRESS,ON_HOLD) 지정할 수 있습니다.")
	@GetMapping
	public ResponseEntity<List<InspectionSummaryResponse>> list(
			@AuthenticationPrincipal CustomUserDetails principal,
			@RequestParam(defaultValue = "IN_PROGRESS") List<InspectionStatus> status
	) {
		return ResponseEntity.ok(inspectionService.list(principal.getUser().getId(), status));
	}

	@Operation(summary = "검사 보류", description = "검사 상태를 보류(ON_HOLD)로 바꿉니다. 입력한 내용은 유지됩니다.")
	@PostMapping("/{id}/hold")
	public ResponseEntity<InspectionDetailResponse> hold(
			@AuthenticationPrincipal CustomUserDetails principal,
			@PathVariable Long id
	) {
		return ResponseEntity.ok(inspectionService.hold(principal.getUser().getId(), id));
	}

	@Operation(summary = "보류 검사 이어하기", description = "보류(ON_HOLD)된 검사를 진행 중(IN_PROGRESS)으로 되돌립니다.")
	@PostMapping("/{id}/resume")
	public ResponseEntity<InspectionDetailResponse> resume(
			@AuthenticationPrincipal CustomUserDetails principal,
			@PathVariable Long id
	) {
		return ResponseEntity.ok(inspectionService.resume(principal.getUser().getId(), id));
	}

	@Operation(summary = "검사 상세", description = "기본정보와 항목별 저장된 답변을 반환합니다. (이어하기용)")
	@GetMapping("/{id}")
	public ResponseEntity<InspectionDetailResponse> detail(
			@AuthenticationPrincipal CustomUserDetails principal,
			@PathVariable Long id
	) {
		return ResponseEntity.ok(inspectionService.detail(principal.getUser().getId(), id));
	}

	@Operation(summary = "기본정보·모드 수정", description = "기본정보·모드를 교체합니다. 모드가 바뀌면 저장된 답변을 모두 비우고, 같으면 유지합니다.")
	@PutMapping("/{id}")
	public ResponseEntity<InspectionDetailResponse> restart(
			@AuthenticationPrincipal CustomUserDetails principal,
			@PathVariable Long id,
			@Valid @RequestBody InspectionStartRequest request
	) {
		return ResponseEntity.ok(inspectionService.restart(principal.getUser().getId(), id, request));
	}

	@Operation(summary = "항목 답변 저장", description = "항목 1개의 답변을 저장(덮어쓰기)합니다. 내용이 모두 비어 있으면 삭제됩니다.")
	@PutMapping("/{id}/answers/{itemId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void saveAnswer(
			@AuthenticationPrincipal CustomUserDetails principal,
			@PathVariable Long id,
			@PathVariable Long itemId,
			@Valid @RequestBody InspectionAnswerRequest request
	) {
		inspectionService.saveAnswer(principal.getUser().getId(), id, itemId, request);
	}

	@Operation(summary = "재검사 후 값 기록", description = "항목의 가장 최근 재검사 이력에 재검사 후 입력된 값(요약)을 기록합니다.")
	@PutMapping("/{id}/rechecks/{itemId}/result")
	public InspectionRecheckResponse recordRecheckResult(
			@AuthenticationPrincipal CustomUserDetails principal,
			@PathVariable Long id,
			@PathVariable Long itemId,
			@Valid @RequestBody InspectionRecheckResultRequest request
	) {
		return inspectionService.recordRecheckResult(principal.getUser().getId(), id, itemId, request);
	}

	@Operation(
			summary = "항목 재검사 사유 기록",
			description = "항목을 다시 검사하기 전에 사유를 기록합니다. keepPrevious=false 면 저장된 답변을 지우고, true 면 이전 값을 유지합니다."
	)
	@PostMapping("/{id}/rechecks/{itemId}")
	public ResponseEntity<InspectionRecheckResponse> recordRecheck(
			@AuthenticationPrincipal CustomUserDetails principal,
			@PathVariable Long id,
			@PathVariable Long itemId,
			@Valid @RequestBody InspectionRecheckRequest request
	) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(inspectionService.recordRecheck(principal.getUser().getId(), id, itemId, request));
	}

	@Operation(
			summary = "검사 완료",
			description = "검사를 완료(COMPLETED) 처리하고, 입력값이 채워진 결과 PDF 를 파일 보관함에 저장합니다."
	)
	@PostMapping(path = "/{id}/complete", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<InspectionDetailResponse> complete(
			@AuthenticationPrincipal CustomUserDetails principal,
			@PathVariable Long id,
			@RequestParam("file") MultipartFile file,
			@RequestParam(required = false) String fileName,
			@RequestParam(defaultValue = "0") int okCount,
			@RequestParam(defaultValue = "0") int ngCount,
			@RequestParam(defaultValue = "0") int skipCount
	) {
		return ResponseEntity.ok(inspectionService.complete(
				principal.getUser().getId(), id, file, fileName, okCount, ngCount, skipCount
		));
	}

	@Operation(summary = "결과 PDF", description = "완료된 검사의 저장된 결과 PDF 를 반환합니다. download=true 면 첨부 다운로드.")
	@GetMapping("/{id}/file")
	public ResponseEntity<Resource> file(
			@AuthenticationPrincipal CustomUserDetails principal,
			@PathVariable Long id,
			@RequestParam(defaultValue = "false") boolean download
	) {
		InspectionService.ResultFile result = inspectionService.loadResultFile(principal.getUser().getId(), id);
		String encoded = URLEncoder.encode(result.fileName(), StandardCharsets.UTF_8).replace("+", "%20");
		return ResponseEntity.ok()
				.contentType(MediaType.APPLICATION_PDF)
				.header(
						HttpHeaders.CONTENT_DISPOSITION,
						(download ? "attachment" : "inline") + "; filename*=UTF-8''" + encoded
				)
				.body(result.resource());
	}

	@Operation(summary = "진행 중·보류 검사 삭제", description = "완료되지 않은 검사(진행 중·보류)를 삭제합니다.")
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void discard(
			@AuthenticationPrincipal CustomUserDetails principal,
			@PathVariable Long id
	) {
		inspectionService.discard(principal.getUser().getId(), id);
	}
}
