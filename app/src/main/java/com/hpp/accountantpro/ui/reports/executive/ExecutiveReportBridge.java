package com.hpp.accountantpro.ui.reports.executive;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.concurrent.atomic.AtomicReference;

public final class ExecutiveReportBridge {

    public interface FinancialDataProvider {
        @Nullable
        ExecutiveReportModels.FinancialReportPayload load(@NonNull Context context,
                                                          @NonNull ExecutiveReportModels.ReportType type,
                                                          long startMs,
                                                          long endMs,
                                                          @NonNull ExecutiveReportModels.DatePreset preset);
    }

    public interface StatementDataProvider {
        @Nullable
        ExecutiveReportModels.StatementPayload load(@NonNull Context context,
                                                    @Nullable String partnerId,
                                                    @Nullable String accountId,
                                                    long startMs,
                                                    long endMs);
    }

    public interface ExportHandler {
        void onExportFinancial(@NonNull Context context,
                               @NonNull ExecutiveReportModels.ExportAction action,
                               @NonNull ExecutiveReportModels.FinancialReportPayload payload,
                               long startMs,
                               long endMs);

        void onExportStatement(@NonNull Context context,
                               @NonNull ExecutiveReportModels.ExportAction action,
                               @NonNull ExecutiveReportModels.StatementPayload payload,
                               long startMs,
                               long endMs);
    }

    private static final AtomicReference<FinancialDataProvider> FIN_PROVIDER = new AtomicReference<>();
    private static final AtomicReference<StatementDataProvider> STMT_PROVIDER = new AtomicReference<>();
    private static final AtomicReference<ExportHandler> EXPORT_HANDLER = new AtomicReference<>();

    private ExecutiveReportBridge() {}

    public static void setFinancialDataProvider(@Nullable FinancialDataProvider provider) {
        FIN_PROVIDER.set(provider);
    }

    @Nullable
    public static FinancialDataProvider getFinancialDataProvider() {
        return FIN_PROVIDER.get();
    }

    public static void setStatementDataProvider(@Nullable StatementDataProvider provider) {
        STMT_PROVIDER.set(provider);
    }

    @Nullable
    public static StatementDataProvider getStatementDataProvider() {
        return STMT_PROVIDER.get();
    }

    public static void setExportHandler(@Nullable ExportHandler handler) {
        EXPORT_HANDLER.set(handler);
    }

    @Nullable
    public static ExportHandler getExportHandler() {
        return EXPORT_HANDLER.get();
    }
}
