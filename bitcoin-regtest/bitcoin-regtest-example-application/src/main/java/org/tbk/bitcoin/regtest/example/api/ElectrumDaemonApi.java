package org.tbk.bitcoin.regtest.example.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.tbk.electrum.ElectrumDaemon;
import org.tbk.electrum.model.DaemonInfo;

@RestController
@RequestMapping("/api/v1/electrum")
@RequiredArgsConstructor
public class ElectrumDaemonApi {

    @NonNull
    private final ElectrumDaemon electrumClient;

    @GetMapping(path = "/status")
    public ResponseEntity<StatusResponse> status() {
        return ResponseEntity.ok(StatusResponse.from(electrumClient.getInfo()));
    }

    record StatusResponse(
            @JsonProperty("network") String network,
            @JsonProperty("path") String path,
            @JsonProperty("server") String server,
            @JsonProperty("blockchain_height") int blockchainHeight,
            @JsonProperty("server_height") int serverHeight,
            @JsonProperty("spv_nodes") int spvNodes,
            @JsonProperty("connected") boolean connected,
            @JsonProperty("auto_connect") boolean autoConnect,
            @JsonProperty("version") String version) {

        static StatusResponse from(DaemonInfo info) {
            return new StatusResponse(info.getNetwork(), info.getPath(), info.getServer(),
                    info.getBlockchainHeight(), info.getServerHeight(), info.getSpvNodes(),
                    info.isConnected(), info.isAutoConnect(), info.getVersion());
        }
    }
}
