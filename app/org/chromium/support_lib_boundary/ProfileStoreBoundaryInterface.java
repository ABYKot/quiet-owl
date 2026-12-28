package org.chromium.support_lib_boundary;
public interface ProfileStoreBoundaryInterface {
    java.lang.reflect.InvocationHandler getOrCreateProfile(String name);
    java.util.List<String> getAllProfileNames();
    boolean deleteProfile(String name);
}
