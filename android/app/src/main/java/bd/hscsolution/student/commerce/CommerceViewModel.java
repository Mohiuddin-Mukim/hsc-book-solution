package bd.hscsolution.student.commerce;

import androidx.lifecycle.*;

import java.util.*;
import java.util.concurrent.*;

public final class CommerceViewModel extends ViewModel {
    private final CommerceRepository repo;
    private final MutableLiveData<List<CommerceModels.StudentPlan>> plans = new MutableLiveData<>();
    private final MutableLiveData<List<CommerceModels.Order>> transactions = new MutableLiveData<>();
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<List<CommerceModels.Notification>> notifications = new MutableLiveData<>();
    private final MutableLiveData<String> transactionDetailUrl = new MutableLiveData<>();

    public CommerceViewModel(CommerceRepository r) { repo = r; }

    public LiveData<List<CommerceModels.StudentPlan>> plans() { return plans; }
    public LiveData<List<CommerceModels.Order>> transactions() { return transactions; }
    public LiveData<String> error() { return error; }
    public LiveData<List<CommerceModels.Notification>> notifications() { return notifications; }
    public LiveData<String> transactionDetailUrl() { return transactionDetailUrl; }

    public void load() {
        Executors.newSingleThreadExecutor().execute(() -> {
            try { plans.postValue(repo.studentPlans()); }
            catch (Exception e) { error.postValue(bd.hscsolution.student.network.UserFacingError.message(e)); }
        });
    }

    public void openTransactionDetail(String id) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try { transactionDetailUrl.postValue(repo.transactionDetailLink(id).url()); }
            catch (Exception e) { error.postValue(bd.hscsolution.student.network.UserFacingError.message(e)); }
        });
    }

    public void loadTransactions() {
        Executors.newSingleThreadExecutor().execute(() -> {
            try { transactions.postValue(repo.transactions()); }
            catch (Exception e) { error.postValue(bd.hscsolution.student.network.UserFacingError.message(e)); }
        });
    }

    public void loadNotifications() {
        Executors.newSingleThreadExecutor().execute(() -> {
            try { notifications.postValue(repo.unreadNotifications()); }
            catch (Exception failure) { error.postValue(bd.hscsolution.student.network.UserFacingError.message(failure)); }
        });
    }

    public void markNotificationRead(String id) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try { repo.markNotificationRead(id); }
            catch (Exception failure) { error.postValue(bd.hscsolution.student.network.UserFacingError.message(failure)); }
        });
    }


}
