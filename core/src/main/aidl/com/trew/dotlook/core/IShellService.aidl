package com.trew.dotlook.core;

interface IShellService {
    void destroy() = 16777114; // transaction id reserved by Shizuku for shutdown
    String run(in String[] args) = 1;
}
