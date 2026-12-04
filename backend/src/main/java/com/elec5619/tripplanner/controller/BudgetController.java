package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.BudgetResponse;
import com.elec5619.tripplanner.dto.UpdatePersonalBudgetRequest;
import com.elec5619.tripplanner.service.BudgetService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/trips/{tripId}/budget")
public class BudgetController {

    private final BudgetService budgetService;

    public BudgetController(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<BudgetResponse>> getBudgetSummary(
            @PathVariable Long tripId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Budget summary retrieved successfully",
                        budgetService.getBudgetSummary(tripId, userId)
                )
        );
    }

    /**
     * The caller's own personal budget. There is no path to anyone else's:
     * the member is taken from the session, never from the request.
     *
     * The refreshed summary comes back with it, because changing the figure
     * changes what the page is showing — "remaining" and whether the member
     * is over — and a second round trip to find that out would let the two
     * disagree in between.
     */
    @PutMapping("/personal")
    public ResponseEntity<ApiResponse<BudgetResponse>> updatePersonalBudget(
            @PathVariable Long tripId,
            @Valid @RequestBody UpdatePersonalBudgetRequest request,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Personal budget updated successfully",
                        budgetService.updatePersonalBudget(
                                tripId, userId, request.personalBudget())
                )
        );
    }
}
