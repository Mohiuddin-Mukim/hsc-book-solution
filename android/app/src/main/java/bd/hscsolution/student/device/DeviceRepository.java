package bd.hscsolution.student.device;

import bd.hscsolution.student.network.ApiClient;
import bd.hscsolution.student.network.ApiErrorMapper;
import retrofit2.Response;
import java.util.List;

public final class DeviceRepository {
    private final DeviceApi api;
    public DeviceRepository(ApiClient client) { api = client.deviceApi(); }

    private static <T> T body(Response<T> r) throws Exception {
        if (!r.isSuccessful() || r.body() == null) throw ApiErrorMapper.from(r);
        return r.body();
    }

    public List<DeviceModels.Device> devices() throws Exception { return body(api.myDevices().execute()); }
    public DeviceModels.Policy policy() throws Exception { return body(api.policy().execute()); }
    public DeviceModels.SignOutOthers signOutOthers() throws Exception { return body(api.signOutOthers().execute()); }
}
