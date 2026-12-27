// SPDX-License-Identifier: Apache-2.0
//
// Grouped lists: one surface around the rows, a line between them, and rows that still work.
import { fireEvent, render, screen } from "@testing-library/react-native";
import { StyleSheet } from "react-native";
import { LinkRow, List } from "../src/components/ui";

const style = (testID: string) => StyleSheet.flatten(screen.getByTestId(testID).props.style);

describe("List", () => {
  it("draws one surface with a line between the rows, and leaves out empty rows", async () => {
    await render(
      <List testID="list">
        <LinkRow title="One" testID="one" onPress={() => {}} />
        {null}
        <LinkRow title="Two" testID="two" onPress={() => {}} />
      </List>,
    );
    // Row, line, row.
    expect(screen.getByTestId("list").children).toHaveLength(3);
    expect(style("list").borderWidth).toBe(1);
    expect(style("one").borderWidth).toBeUndefined();
    expect(style("one").minHeight).toBeGreaterThanOrEqual(48);
  });

  it("shows nothing without rows", async () => {
    await render(<List testID="list">{[]}</List>);
    expect(screen.queryByTestId("list")).toBeNull();
  });

  it("keeps the row a button with its whole text as the name", async () => {
    const onPress = jest.fn();
    await render(
      <List>
        <LinkRow title="Alma" meta="Child" badge="1 change waiting" onPress={onPress} />
      </List>,
    );
    await fireEvent.press(screen.getByRole("button", { name: "Alma. Child. 1 change waiting" }));
    expect(onPress).toHaveBeenCalledTimes(1);
  });

  it("leaves a row outside a list as its own card", async () => {
    await render(<LinkRow title="Help" testID="help" onPress={() => {}} />);
    expect(style("help").borderWidth).toBe(1);
  });
});
