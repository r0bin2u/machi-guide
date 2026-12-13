package com.machiguide.utils;

public interface ILock {

    /**
     * Try to get lock, non-blocking mode
     * @param timeoutSec  The lock expires after the timeout and is automatically released
     * @return
     */
    boolean tryLock(Long timeoutSec);

    /**
     * Release lock
     */
    void unlock();
}
