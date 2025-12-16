package com.example.expensetracker;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ExpenseListFragment extends Fragment {

    private RecyclerView recyclerView;
    private ExpenseAdapter adapter;
    private ProgressBar progressBar;
    private TextView tvEmpty;
    private List<Expense> expenseList;
    private LinearLayoutManager layoutManager;

    private static final String TAG = "ExpenseListFragment";
    private static final int PAGE_START = 1;
    private static final int PAGE_LIMIT = 20;

    private boolean isLoading = false;
    private boolean isLastPage = false;
    private int currentPage = PAGE_START;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_expense_list, container, false);

        recyclerView = view.findViewById(R.id.recycler_view_expenses);
        progressBar = view.findViewById(R.id.progressBar);
        tvEmpty = view.findViewById(R.id.tv_empty);

        layoutManager = new LinearLayoutManager(getContext());
        recyclerView.setLayoutManager(layoutManager);

        expenseList = new ArrayList<>();
        adapter = new ExpenseAdapter(getContext(), expenseList);
        recyclerView.setAdapter(adapter);

        recyclerView.addOnScrollListener(new PaginationScrollListener(layoutManager) {
            @Override
            protected void loadMoreItems() {
                isLoading = true;
                currentPage++;
                loadNextPage();
            }

            @Override
            public boolean isLastPage() {
                return isLastPage;
            }

            @Override
            public boolean isLoading() {
                return isLoading;
            }
        });

        setupSwipeToDelete();
        loadFirstPage();

        return view;
    }

    private void loadFirstPage() {
        progressBar.setVisibility(View.VISIBLE);
        tvEmpty.setVisibility(View.GONE);

        ApiService apiService = RetrofitClient.getApiService();
        Call<List<Expense>> call = apiService.getExpenses(currentPage, PAGE_LIMIT);

        call.enqueue(new Callback<List<Expense>>() {
            @Override
            public void onResponse(Call<List<Expense>> call, Response<List<Expense>> response) {
                progressBar.setVisibility(View.GONE);

                if (response.isSuccessful() && response.body() != null) {
                    List<Expense> expenses = response.body();
                    expenseList.addAll(expenses);
                    adapter.notifyDataSetChanged();

                    if (expenseList.isEmpty()) {
                        tvEmpty.setVisibility(View.VISIBLE);
                    }

                    if (expenses.size() < PAGE_LIMIT) {
                        isLastPage = true;
                    }

                    Log.d(TAG, "Loaded page " + currentPage + " with " + expenses.size() + " expenses");
                } else {
                    Toast.makeText(getContext(), "Failed to load expenses", Toast.LENGTH_SHORT).show();
                    Log.e(TAG, "Response not successful: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<List<Expense>> call, Throwable t) {
                progressBar.setVisibility(View.GONE);
                tvEmpty.setVisibility(View.VISIBLE);
                Toast.makeText(getContext(), "Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                Log.e(TAG, "API call failed", t);
            }
        });
    }

    private void loadNextPage() {
        Log.d(TAG, "Loading page " + currentPage);

        adapter.addLoadingFooter();

        ApiService apiService = RetrofitClient.getApiService();
        Call<List<Expense>> call = apiService.getExpenses(currentPage, PAGE_LIMIT);

        call.enqueue(new Callback<List<Expense>>() {
            @Override
            public void onResponse(Call<List<Expense>> call, Response<List<Expense>> response) {
                adapter.removeLoadingFooter();
                isLoading = false;

                if (response.isSuccessful() && response.body() != null) {
                    List<Expense> expenses = response.body();
                    adapter.addAll(expenses);

                    if (expenses.size() < PAGE_LIMIT) {
                        isLastPage = true;
                    }

                    Log.d(TAG, "Loaded page " + currentPage + " with " + expenses.size() + " expenses");
                } else {
                    Toast.makeText(getContext(), "Failed to load more expenses", Toast.LENGTH_SHORT).show();
                    Log.e(TAG, "Response not successful: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<List<Expense>> call, Throwable t) {
                adapter.removeLoadingFooter();
                isLoading = false;
                Toast.makeText(getContext(), "Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                Log.e(TAG, "API call failed", t);
            }
        });
    }

    private void setupSwipeToDelete() {
        SwipeToDeleteCallback swipeToDeleteCallback = new SwipeToDeleteCallback(getContext()) {
            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getAdapterPosition();
                Expense expense = adapter.getItem(position);
                showDeleteConfirmation(expense, position);
            }
        };

        ItemTouchHelper itemTouchHelper = new ItemTouchHelper(swipeToDeleteCallback);
        itemTouchHelper.attachToRecyclerView(recyclerView);
    }

    private void showDeleteConfirmation(Expense expense, int position) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Delete Expense")
                .setMessage("Are you sure you want to delete this expense?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    deleteExpense(expense, position);
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    adapter.notifyItemChanged(position);
                })
                .setOnCancelListener(dialog -> {
                    adapter.notifyItemChanged(position);
                })
                .show();
    }

    private void deleteExpense(Expense expense, int position) {
        ApiService apiService = RetrofitClient.getApiService();
        Call<Void> call = apiService.deleteExpense(expense.getId());

        call.enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) {
                    adapter.removeItem(position);
                    Toast.makeText(getContext(), "Expense deleted", Toast.LENGTH_SHORT).show();
                    Log.d(TAG, "Deleted expense: " + expense.getId());

                    if (adapter.getItemCount() == 0) {
                        tvEmpty.setVisibility(View.VISIBLE);
                    }
                } else {
                    Toast.makeText(getContext(), "Failed to delete expense", Toast.LENGTH_SHORT).show();
                    adapter.notifyItemChanged(position);
                    Log.e(TAG, "Delete failed: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                Toast.makeText(getContext(), "Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                adapter.notifyItemChanged(position);
                Log.e(TAG, "Delete API call failed", t);
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isLoading) {
            refreshList();
        }
    }

    private void refreshList() {
        currentPage = PAGE_START;
        isLastPage = false;
        expenseList.clear();
        adapter.notifyDataSetChanged();
        loadFirstPage();
    }
}