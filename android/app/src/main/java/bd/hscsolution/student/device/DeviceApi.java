package bd.hscsolution.student.device;

import java.util.List;
import retrofit2.Call;
import retrofit2.http.*;

public interface DeviceApi {
    @GET("student/devices")
    Call<List<DeviceModels.Device>> myDevices();

    @GET("student/device-policy")
    Call<DeviceModels.Policy> policy();

    @POST("student/devices/sign-out-others")
    Call<DeviceModels.SignOutOthers> signOutOthers();
}
