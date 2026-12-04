package com.hpp.accountantpro.ui.reports;

import android.app.Application;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ReportsViewModel extends AndroidViewModel {

    private final ReportsDao dao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    // للملخص أسفل الشاشة
    private final MutableLiveData<Double> categoryTotalAmount = new MutableLiveData<>();
    private final MutableLiveData<Integer> categoryTotalCount = new MutableLiveData<>();

    public ReportsViewModel(Application app) {
        super(app);
        dao = AppDatabase.getDatabase(app).reportsDao();
    }

    public LiveData<Double> getCategoryTotalAmount() { return categoryTotalAmount; }
    public LiveData<Integer> getCategoryTotalCount() { return categoryTotalCount; }

    // 1. دالة جلب بيانات التقرير للطباعة (كما هي سابقاً)
    public LiveData<List<ReportsDao.ReportRow>> getReportData(String type, long from, long to) {
        MutableLiveData<List<ReportsDao.ReportRow>> data = new MutableLiveData<>();
        executor.execute(() -> {
            List<ReportsDao.ReportRow> result = fetchReportDataInternal(type, from, to);
            data.postValue(result);
        });
        return data;
    }

    // 2. دالة حساب الملخص العام للقسم (تحديث الكارد السفلي)
    public void calculateCategorySummary(int categoryIndex, long from, long to) {
        executor.execute(() -> {
            double total = 0;
            int count = 0;

            // نستخدم ReportRow مؤقتاً لجلب الإجماليات
            ReportsDao.ReportRow summaryRow = null;

            if (categoryIndex == 1) { // مبيعات
                summaryRow = dao.getDailySalesSummary(from, to);
            } else if (categoryIndex == 2) { // مشتريات
                summaryRow = dao.getDailyPurchasesSummary(from, to);
            }
            // يمكن إضافة منطق للمخازن والمالية

            if (summaryRow != null) {
                total = summaryRow.total;
                count = (int) summaryRow.count;
            }

            categoryTotalAmount.postValue(total);
            categoryTotalCount.postValue(count);
        });
    }

    // منطق داخلي لفصل الكود
    private List<ReportsDao.ReportRow> fetchReportDataInternal(String type, long from, long to) {
        switch (type) {
            case "SALES_CUSTOMER": return dao.getSalesByCustomer(from, to);
            case "SALES_ITEM": return dao.getSalesByProduct(from, to);
            case "PURCHASE_SUPPLIER": return dao.getPurchasesBySupplier(from, to);
            case "PURCHASE_ITEM": return dao.getPurchasesByProduct(from, to);
            case "STOCK_VALUATION": return dao.getInventoryValuation();
            case "STOCK_LOW": return dao.getLowStockItems();
            default: return null;
        }
    }
}