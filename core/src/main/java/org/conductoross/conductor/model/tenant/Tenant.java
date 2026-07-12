/*
 * Copyright 2026 Conductor Authors.
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 * <p>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 */
package org.conductoross.conductor.model.tenant;

import java.util.Objects;

public class Tenant {

    private String id;
    private String name;

    public Tenant() {}

    public Tenant(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public static Tenant of(String id, String name) {
        return new Tenant(id, name);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof Tenant tenant)) {
            return false;
        }
        return Objects.equals(id, tenant.id) && Objects.equals(name, tenant.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name);
    }
}
