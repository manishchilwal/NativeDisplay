package com.example.nativedisplay;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.clevertap.android.sdk.CleverTapAPI;
import com.google.android.material.snackbar.Snackbar;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Landing page of the demo: build an event with properties, raise it through the
 * already integrated CleverTap SDK, then open the Native Display screen.
 */
public class MainActivity extends AppCompatActivity {

    private EditText eventNameInput;
    private LinearLayout propertiesContainer;
    private View lastEventCard;
    private TextView lastEventName;
    private TextView lastEventProperties;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        eventNameInput = findViewById(R.id.event_name_input);
        propertiesContainer = findViewById(R.id.properties_container);
        lastEventCard = findViewById(R.id.last_event_card);
        lastEventName = findViewById(R.id.last_event_name);
        lastEventProperties = findViewById(R.id.last_event_properties);

        findViewById(R.id.add_property_button).setOnClickListener(v -> addPropertyRow("", ""));
        findViewById(R.id.raise_event_button).setOnClickListener(v -> raiseEvent());
        findViewById(R.id.open_native_display_button).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, NativeDisplay.class)));

        // Suggested properties so a campaign can be triggered straight away.
        addPropertyRow("product_name", "Nike Air Max");
        addPropertyRow("price", "2499");
        addPropertyRow("category", "Footwear");
        addPropertyRow("is_new_user", "true");
    }

    /** Adds one editable "property name -> property value" row. */
    private void addPropertyRow(String name, String value) {
        View row = getLayoutInflater().inflate(R.layout.item_event_property, propertiesContainer, false);
        ((EditText) row.findViewById(R.id.property_name_input)).setText(name);
        ((EditText) row.findViewById(R.id.property_value_input)).setText(value);
        row.findViewById(R.id.remove_property_button)
                .setOnClickListener(v -> propertiesContainer.removeView(row));
        propertiesContainer.addView(row);
    }

    private void raiseEvent() {
        String eventName = eventNameInput.getText().toString().trim();
        if (TextUtils.isEmpty(eventName)) {
            showMessage(getString(R.string.error_event_name_required));
            return;
        }

        Map<String, Object> properties = new LinkedHashMap<>();
        for (int i = 0; i < propertiesContainer.getChildCount(); i++) {
            View row = propertiesContainer.getChildAt(i);
            String name = ((EditText) row.findViewById(R.id.property_name_input))
                    .getText().toString().trim();
            String value = ((EditText) row.findViewById(R.id.property_value_input))
                    .getText().toString().trim();

            if (TextUtils.isEmpty(name)) {
                showMessage(getString(R.string.error_property_name_required));
                return;
            }
            if (properties.containsKey(name)) {
                showMessage(getString(R.string.error_duplicate_property_names));
                return;
            }
            properties.put(name, toTypedValue(value));
        }

        CleverTapAPI cleverTapAPI = CleverTapAPI.getDefaultInstance(this);
        if (cleverTapAPI == null) {
            showMessage(getString(R.string.error_clevertap_unavailable));
            return;
        }

        cleverTapAPI.pushEvent(eventName, properties);
        showLastEvent(eventName, properties);
        showMessage(getString(R.string.event_raised_successfully));
    }

    /** Sends numbers as numbers and true/false as booleans, everything else as text. */
    private Object toTypedValue(String value) {
        if ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value)) {
            return Boolean.parseBoolean(value);
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ignored) {
            // not a whole number
        }
        try {
            return Double.valueOf(value);
        } catch (NumberFormatException ignored) {
            // not a decimal number
        }
        return value;
    }

    /** Shows the event that was just raised — for the demo only. */
    private void showLastEvent(String eventName, Map<String, Object> properties) {
        lastEventName.setText(eventName);

        StringBuilder summary = new StringBuilder();
        for (Map.Entry<String, Object> property : properties.entrySet()) {
            if (summary.length() > 0) {
                summary.append('\n');
            }
            summary.append(property.getKey()).append(": ").append(property.getValue());
        }
        lastEventProperties.setText(summary.toString());
        lastEventProperties.setVisibility(summary.length() > 0 ? View.VISIBLE : View.GONE);
        lastEventCard.setVisibility(View.VISIBLE);
    }

    private void showMessage(String message) {
        Snackbar.make(findViewById(R.id.main), message, Snackbar.LENGTH_SHORT).show();
    }
}
