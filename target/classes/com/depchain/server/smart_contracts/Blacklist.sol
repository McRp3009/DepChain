// SPDX-License-Identifier: MIT
pragma solidity 0.8.26;

contract Blacklist {

    mapping(address => bool) private blacklisted;
    address private admin;

    event AddedToBlacklist(address indexed account);
    event RemovedFromBlacklist(address indexed account);

    modifier onlyAdmin() {
        require(msg.sender == admin, "Not authorized");
        _;
    }

    constructor() {
        admin = msg.sender; // Set contract deployer as admin
    }

    function addToBlacklist(address _account) external onlyAdmin returns (bool) {
        blacklisted[_account] = true;
        emit AddedToBlacklist(_account);
        return true;
    }

    function removeFromBlacklist(address _account) external onlyAdmin returns (bool) {
        blacklisted[_account] = false;
        emit RemovedFromBlacklist(_account);
        return true;
    }

    function isBlacklisted(address _account) external view returns (bool) {
        return blacklisted[_account];
    }

    function getAdmin() external view returns (address)  {
        return admin;
    }

}