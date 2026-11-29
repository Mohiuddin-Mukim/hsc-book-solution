package bd.hscsolution.student.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import bd.hscsolution.student.HscApplication;
import bd.hscsolution.student.R;
import bd.hscsolution.student.device.DeviceViewModel;
import bd.hscsolution.student.device.DeviceViewModelFactory;

public final class DevicesFragment extends Fragment {
    public DevicesFragment() {
        super(R.layout.fragment_devices);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle state) {
        super.onViewCreated(v, state);
        var c = ((HscApplication) requireActivity().getApplication()).container();
        var vm = new ViewModelProvider(this, new DeviceViewModelFactory(c.deviceRepository))
                .get(DeviceViewModel.class);

        ProgressBar progress = v.findViewById(R.id.progress);
        TextView error = v.findViewById(R.id.error);
        TextView policy = v.findViewById(R.id.policyText);
        LinearLayout list = v.findViewById(R.id.deviceList);
        Button reset = v.findViewById(R.id.signOutOthersButton);

        vm.state().observe(getViewLifecycleOwner(), s -> {
            progress.setVisibility(s instanceof DeviceViewModel.Loading ? View.VISIBLE : View.GONE);
            if (s instanceof DeviceViewModel.Error e) {
                error.setText(e.message());
                error.setVisibility(View.VISIBLE);
                return;
            }
            error.setVisibility(View.GONE);
            if (s instanceof DeviceViewModel.Ready r) {
                policy.setText("Device limit: " + r.policy().maxActiveDevices()
                        + " active device(s). You can sign out other sessions when needed.");
                list.removeAllViews();
                for (var d : r.devices()) {
                    TextView card = new TextView(requireContext());
                    String label = (d.current() ? "THIS DEVICE\n" : "")
                            + safe(d.deviceName(), "Android device") + "\n"
                            + d.platform() + " • App " + safe(d.appVersion(), "unknown") + "\n"
                            + "Status: " + d.status() + "\nLast seen: " + safe(d.lastSeenAt(), "Not available");
                    card.setText(label);
                    card.setTextSize(14);
                    card.setTextColor(requireContext().getColor(R.color.text_primary));
                    card.setPadding(16, 16, 16, 16);
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                    );
                    params.setMargins(0, 0, 0, 10);
                    list.addView(card, params);
                }
                reset.setEnabled(r.devices().stream()
                        .anyMatch(d -> !d.current() && "ACTIVE".equals(d.status())));
            } else if (s instanceof DeviceViewModel.ActionDone a) {
                Toast.makeText(requireContext(), a.message(), Toast.LENGTH_LONG).show();
            }
        });

        reset.setOnClickListener(x -> new AlertDialog.Builder(requireContext())
                .setTitle("Sign out other devices?")
                .setMessage("Other active sessions will be signed out. This does not delete your account or offline files. You can sign in again on a device later, subject to the device limit.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Sign out", (d, w) -> vm.signOutOthers())
                .show());
        vm.load();
    }

    private static String safe(String s, String f) {
        return s == null || s.isBlank() ? f : s;
    }
}