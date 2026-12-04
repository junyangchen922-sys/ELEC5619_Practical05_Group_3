package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.BalanceResponse;
import com.elec5619.tripplanner.dto.ExpenseResponse;
import com.elec5619.tripplanner.dto.RecordExpenseRequest;
import com.elec5619.tripplanner.service.ExpenseService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/trips/{tripId}")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @PostMapping("/expenses")
    public ResponseEntity<ApiResponse<ExpenseResponse>> recordExpense(
            @PathVariable Long tripId,
            Authentication authentication,
            @Valid @RequestBody RecordExpenseRequest request
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        ExpenseResponse expense =
                expenseService.recordExpense(tripId, userId, request);

        String message = Boolean.TRUE.equals(expense.budgetExceeded())
                ? "Expense recorded successfully; total spending now exceeds the group budget"
                : "Expense recorded successfully";

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(message, expense));
    }

    @GetMapping("/expenses")
    public ResponseEntity<ApiResponse<List<ExpenseResponse>>> getExpenses(
            @PathVariable Long tripId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Expenses retrieved successfully",
                        expenseService.getExpenses(tripId, userId)
                )
        );
    }

    @GetMapping("/balances")
    public ResponseEntity<ApiResponse<List<BalanceResponse>>> getBalances(
            @PathVariable Long tripId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Balances retrieved successfully",
                        expenseService.getBalances(tripId, userId)
                )
        );
    }
}
