package org.tbk.electrum.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// A small, predefined subset of available config keys
// see https://github.com/spesmilo/electrum/blob/4.6.0b1/electrum/simple_config.py#L609
@Getter
@RequiredArgsConstructor
public enum ConfigKey {
    network_proxy("proxy"),
    network_proxy_user("proxy_user"),
    network_proxy_password("proxy_password"),
    network_proxy_enabled("enable_proxy"),
    network_skipmerklecheck("skipmerklecheck"),
    network_server("server"),
    network_offline("offline"),
    network_auto_connect("auto_connect"),
    network_oneserver("oneserver"),
    network_timeout("network_timeout"),

    rpc_user("rpcuser"),
    rpc_password("rpcpassword"),
    rpc_host("rpchost"),
    rpc_port("rpcport"),
    rpc_socket_type("rpcsock"),
    rpc_socket_filepath("rpcsockpath"),

    fee_policy_default("fee_policy.default"),
    fee_policy_lightning("fee_policy.lnwatcher"),
    fee_policy_swaps("fee_policy.swaps"),

    log_to_file("log_to_file"),
    logs_num_files_keep("logs_num_files_keep"),

    wallet_spend_confirmed_only("confirmed_only"),
    wallet_freeze_reused_address_utxos("wallet_freeze_reused_address_utxos"),
    wallet_coin_chooser_output_rounding("coin_chooser_output_rounding"),

    check_updates("check_updates"),
    dont_show_testnet_warning("dont_show_testnet_warning");

    private final String key;
}
