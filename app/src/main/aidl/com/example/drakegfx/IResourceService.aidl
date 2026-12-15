package com.example.drakegfx;

import android.os.ParcelFileDescriptor;

interface IResourceService {
    void destroy() = 16777114;
    String inspect(String appId, String path, in ParcelFileDescriptor backup) = 1;
    void replace(String appId, String path, String expected, String desired, in ParcelFileDescriptor source) = 2;
}
