package bd.hscsolution.student.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.annotation.*;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.Locale;

import bd.hscsolution.student.HscApplication;
import bd.hscsolution.student.R;
import bd.hscsolution.student.commerce.CommerceModels;
import bd.hscsolution.student.commerce.CommerceViewModel;
import bd.hscsolution.student.commerce.CommerceViewModelFactory;

public final class TransactionHistoryFragment extends Fragment {
    private CommerceViewModel vm;
    private SwipeRefreshLayout refresh;
    private ProgressBar progress;
    private TextView error;

    public TransactionHistoryFragment() { super(R.layout.fragment_transaction_history); }

    @Override public void onViewCreated(@NonNull View v, @Nullable Bundle b) {
        vm = new ViewModelProvider(this, new CommerceViewModelFactory(((HscApplication) requireActivity().getApplication()).container().commerceRepository)).get(CommerceViewModel.class);
        LinearLayout list=v.findViewById(R.id.transactionList); TextView empty=v.findViewById(R.id.transactionEmpty); progress=v.findViewById(R.id.transactionProgress); error=v.findViewById(R.id.transactionError); refresh=v.findViewById(R.id.transactionRefresh);
        refresh.setOnRefreshListener(() -> vm.loadTransactions());
        vm.transactions().observe(getViewLifecycleOwner(), rows -> {
            progress.setVisibility(View.GONE); refresh.setRefreshing(false); list.removeAllViews();
            if(rows==null||rows.isEmpty()){empty.setVisibility(View.VISIBLE);return;} empty.setVisibility(View.GONE);
            LayoutInflater inflater=LayoutInflater.from(requireContext());
            for(CommerceModels.Order o:rows){
                View card=inflater.inflate(R.layout.item_transaction,list,false);
                ((TextView)card.findViewById(R.id.txPlanName)).setText(o.planName());
                ((TextView)card.findViewById(R.id.txAmount)).setText(String.format(Locale.US,"৳%.2f",o.amountMinor()/100.0));
                ((TextView)card.findViewById(R.id.txStatus)).setText(statusLabel(o));
                ((TextView)card.findViewById(R.id.txDate)).setText(o.paidAt()==null?o.createdAt():o.paidAt());
                String trx=o.transactionId()==null?"Pending":o.transactionId(); String method=o.paymentMethod()==null?"—":o.paymentMethod(); String source=o.source()==null?"—":o.source(); String ref=o.referenceCode()==null?"—":o.referenceCode();
                ((TextView)card.findViewById(R.id.txId)).setText("TrxID: "+trx+"  •  Method: "+method);
                ((TextView)card.findViewById(R.id.txValidity)).setText("Reference: "+ref+"  •  "+source+"  •  "+(o.expiresAt()==null?"Status details":("Valid until: "+o.expiresAt())));
                card.setOnClickListener(x -> vm.openTransactionDetail(o.id()));
                list.addView(card);
            }
        });
        vm.transactionDetailUrl().observe(getViewLifecycleOwner(), raw -> { if(raw==null||raw.isBlank()) return; try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(raw)));}catch(ActivityNotFoundException e){error.setText("No browser app is available to open transaction details.");error.setVisibility(View.VISIBLE);ErrorDialog.show(this,"No browser app is available to open transaction details.");} });
        vm.error().observe(getViewLifecycleOwner(), msg -> { if(msg!=null&&!msg.isBlank()){refresh.setRefreshing(false);progress.setVisibility(View.GONE);error.setText(msg);error.setVisibility(View.VISIBLE);ErrorDialog.show(this,msg,()->vm.loadTransactions());} });
        progress.setVisibility(View.VISIBLE); vm.loadTransactions();
    }
    @Override public void onResume(){super.onResume(); if(vm!=null) vm.loadTransactions();}
    private String statusLabel(CommerceModels.Order o){
        if("ACTIVE".equalsIgnoreCase(o.entitlementStatus())&&"PAID".equalsIgnoreCase(o.status())) return "Paid • Active";
        if("EXPIRED".equalsIgnoreCase(o.status())) return "Expired";
        if("REJECTED".equalsIgnoreCase(o.status())) return "Rejected";
        if("PAID".equalsIgnoreCase(o.status())) return "Paid";
        if("FAILED".equalsIgnoreCase(o.status())) return "Failed";
        return "Pending";
    }
}
