package br.com.telico.grade_service.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import br.com.telico.grade_service.dto.BatchGradeRequest;
import br.com.telico.grade_service.dto.BatchGradeRequest.BatchGradeItem;
import br.com.telico.grade_service.dto.BatchGradeResponse;
import br.com.telico.grade_service.dto.BatchGradeResponse.FailedItem;
import br.com.telico.grade_service.dto.GradeResponse;
import br.com.telico.grade_service.dto.RecordGradeRequest;
import br.com.telico.grade_service.dto.UpdateGradeRequest;
import br.com.telico.grade_service.exception.BusinessRuleException;
import br.com.telico.grade_service.exception.DuplicateResourceException;
import br.com.telico.grade_service.exception.ExternalServiceUnavailableException;
import br.com.telico.grade_service.exception.ResourceNotFoundException;

/**
 * Processes grade batches item-by-item without a shared transaction so valid entries
 * are safely persisted even when individual items fail validation, conflict, or dependency checks.
 */
@Service
public class GradeBatchService {

    private final GradeService gradeService;

    public GradeBatchService(GradeService gradeService) {
        this.gradeService = gradeService;
    }

    public BatchGradeResponse processBatch(BatchGradeRequest request) {
        List<GradeResponse> saved = new ArrayList<>();
        List<FailedItem> failed = new ArrayList<>();
        List<BatchGradeItem> items = request.getItems();

        for (int i = 0; i < items.size(); i++) {
            BatchGradeItem item = items.get(i);
            try {
                GradeResponse response;
                if (item.getGradeId() != null) {
                    UpdateGradeRequest update = new UpdateGradeRequest();
                    update.setScore(item.getScore());
                    update.setExcused(item.getExcused());
                    update.setStatus(item.getStatus());
                    update.setFeedback(item.getFeedback());
                    update.setReason(item.getReason());
                    update.setExpectedVersion(item.getExpectedVersion());
                    response = gradeService.update(item.getGradeId(), update);
                } else {
                    RecordGradeRequest create = new RecordGradeRequest();
                    create.setStudentId(item.getStudentId());
                    create.setActivityId(item.getActivityId());
                    create.setScore(item.getScore());
                    create.setExcused(item.getExcused());
                    create.setStatus(item.getStatus());
                    create.setFeedback(item.getFeedback());
                    create.setReason(item.getReason());
                    response = gradeService.record(create, item.getIdempotencyKey());
                }
                saved.add(response);
            } catch (DuplicateResourceException ex) {
                failed.add(toFailed(i, item, HttpStatus.CONFLICT, ex.getMessage()));
            } catch (ResourceNotFoundException ex) {
                failed.add(toFailed(i, item, HttpStatus.NOT_FOUND, ex.getMessage()));
            } catch (BusinessRuleException ex) {
                failed.add(toFailed(i, item, HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage()));
            } catch (AccessDeniedException ex) {
                failed.add(toFailed(i, item, HttpStatus.FORBIDDEN, ex.getMessage()));
            } catch (ExternalServiceUnavailableException ex) {
                failed.add(toFailed(i, item, HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage()));
            } catch (RuntimeException ex) {
                failed.add(toFailed(i, item, HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage()));
            }
        }

        boolean partialSuccess = !saved.isEmpty() && !failed.isEmpty();
        return new BatchGradeResponse(
                items.size(),
                saved.size(),
                failed.size(),
                partialSuccess,
                saved,
                failed
        );
    }

    private FailedItem toFailed(int index, BatchGradeItem item, HttpStatus status, String message) {
        return new FailedItem(
                index,
                item.getGradeId(),
                item.getStudentId(),
                item.getActivityId(),
                status.value(),
                status.getReasonPhrase(),
                message != null ? message : status.getReasonPhrase()
        );
    }
}
