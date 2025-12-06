// SPDX-License-Identifier: MIT
pragma solidity 0.8.26;

import "@openzeppelin/contracts/token/ERC20/ERC20.sol";
import "@openzeppelin/contracts/access/Ownable.sol";
import "./Blacklist.sol";

contract ISTCoin is ERC20 {

    Blacklist private blacklist;

    constructor(address _blacklistAddress) ERC20("IST Coin", "IST") {
        _mint(msg.sender, 100000000);
        blacklist = Blacklist(_blacklistAddress);
    }

    function transfer(address to, uint256 amount) public override returns (bool) {
        address sender = msg.sender;

        require(!blacklist.isBlacklisted(sender), "Sender is Blacklisted");
        require(!blacklist.isBlacklisted(to), "Receiver is Blacklisted");

        return super.transfer(to, amount);
    }

    function decimals() public pure override returns (uint8) {
        return 2;
    }

    function transferFrom(address from, address to, uint256 amount) public override returns (bool) {
        require(!blacklist.isBlacklisted(from), "Sender is Blacklisted");
        require(!blacklist.isBlacklisted(to), "Receiver is Blacklisted");
 
        return super.transferFrom(from, to, amount);
    }

    function getAdminBL() public view returns (address) {
        return blacklist.getAdmin();
    }

}