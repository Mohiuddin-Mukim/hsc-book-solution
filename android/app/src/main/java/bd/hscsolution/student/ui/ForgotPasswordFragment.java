package bd.hscsolution.student.ui;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import bd.hscsolution.student.HscApplication;
import bd.hscsolution.student.R;
import bd.hscsolution.student.auth.PasswordResetViewModel;
import bd.hscsolution.student.auth.PasswordResetViewModelFactory;

public final class ForgotPasswordFragment extends Fragment {
    private TextInputEditText email, otp, password, confirm;
    private TextInputLayout otpLayout, passwordLayout, confirmLayout;
    private MaterialButton primary;
    private ProgressBar progress;
    private TextView message;
    private String challengeId;
    private String resetToken;
    private int step = 1;
    private PasswordResetViewModel vm;

    public ForgotPasswordFragment() { super(R.layout.fragment_forgot_password); }

    @Override public void onViewCreated(@NonNull View v, @Nullable Bundle state) {
        email=v.findViewById(R.id.resetEmailInput); otp=v.findViewById(R.id.otpInput); password=v.findViewById(R.id.newPasswordInput); confirm=v.findViewById(R.id.confirmPasswordInput);
        otpLayout=v.findViewById(R.id.otpLayout); passwordLayout=v.findViewById(R.id.newPasswordLayout); confirmLayout=v.findViewById(R.id.confirmPasswordLayout);
        primary=v.findViewById(R.id.primaryButton); progress=v.findViewById(R.id.resetProgress); message=v.findViewById(R.id.resetMessage);
        vm=new ViewModelProvider(this,new PasswordResetViewModelFactory(((HscApplication)requireActivity().getApplication()).container().authRepository)).get(PasswordResetViewModel.class);
        v.findViewById(R.id.backButton).setOnClickListener(x-> Navigation.findNavController(x).popBackStack());
        primary.setOnClickListener(x->{ if(step==1) request(); else if(step==2) verify(); else reset(); });
        vm.state().observe(getViewLifecycleOwner(), this::render);
    }
    private void request(){ String e=email.getText()==null?"":email.getText().toString().trim(); if(!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()){message.setText("Please enter a valid email address.");ErrorDialog.show(this,"Enter a valid email address.");return;} vm.requestOtp(e); }
    private void verify(){ String o=otp.getText()==null?"":otp.getText().toString().trim(); if(!o.matches("[0-9]{6}")){message.setText("Enter the 6-digit verification code.");ErrorDialog.show(this,"Enter the 6-digit verification code sent to your email.");return;} vm.verifyOtp(challengeId,o); }
    private void reset(){ String p=password.getText()==null?"":password.getText().toString(); String c=confirm.getText()==null?"":confirm.getText().toString(); if(!p.matches("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,200}$")){message.setText("Password must be 8-200 characters and contain upper/lowercase letters and a number.");ErrorDialog.show(this,"Password must be 8–200 characters and include uppercase and lowercase letters plus a number.");return;} if(!p.equals(c)){message.setText("Passwords do not match.");ErrorDialog.show(this,"The new password and confirmation do not match.");return;} vm.reset(resetToken,p); }
    private void render(PasswordResetViewModel.State s){
        boolean loading=s instanceof PasswordResetViewModel.State.Loading; progress.setVisibility(loading?View.VISIBLE:View.GONE); primary.setEnabled(!loading);
        if(s instanceof PasswordResetViewModel.State.OtpSent o){
            if(o.challengeId()==null){ message.setText(o.message()); primary.setText("Send code"); return; }
            challengeId=o.challengeId(); step=2; otpLayout.setVisibility(View.VISIBLE); primary.setText("Verify code"); message.setText(o.message()+" Resend is available in about "+o.resendAfterSeconds()+" seconds.");
        }
        else if(s instanceof PasswordResetViewModel.State.Verified o){step=3; resetToken=o.resetToken(); passwordLayout.setVisibility(View.VISIBLE); confirmLayout.setVisibility(View.VISIBLE); primary.setText("Reset password"); message.setText("Code verified. Choose a new password.");}
        else if(s instanceof PasswordResetViewModel.State.Completed o){message.setText(o.message()); primary.setEnabled(false); primary.setText("Password reset");}
        else if(s instanceof PasswordResetViewModel.State.Error e){message.setText(e.message());ErrorDialog.show(this,e.message());}
    }
}
